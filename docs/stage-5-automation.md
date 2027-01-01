# Stage 5 — Regression automation

Run fast checks before device checks. The JVM suite owns boundary values, state transitions and the HTTP response matrix. Device tests own Compose behavior, Android scheduling and policy, and actual Host integration. Keep one direct test per failure mode where possible and use the real Host path for risks that cross the SDK boundary.

## Run the suites

Use JDK 17 and Android SDK Platform 35. The default run assembles SDK and Host artifacts, runs JVM tests and checks Lint.

```sh
bash scripts/verify.sh
bash scripts/verify.sh --offline
```

For instrumentation, boot a dedicated test AVD and confirm its serial and name. The runner checks both, installs only on that serial, and runs the SDK, local Host and HTTP Host suites in separate instrumentation calls. It leaves the selected AVD running and does not change its network settings.

```sh
bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
```

On API 23 the HTTP suite is replaced by the local fallback smoke. If AndroidJUnit reports `Process crashed` or no completed result, the command fails. Allow the test AVD to settle before repeating the run. A build success or APK install alone is insufficient device evidence.

## Coverage by risk

Read the Stage 1 and 2 acceptance criteria in the [baseline requirements](requirements.md) and [Playground requirements](stage-2-requirements.md). The [HTTP requirements](stage-4-requirements.md) define Stage 4 behavior. Rows with multiple IDs share an integration boundary.

| Requirements | Failure risk | Automated evidence and level |
| --- | --- | --- |
| HOST-01, HOST-02, SDK-03 | Double open, early result, duplicate callback | Public API JVM `allOpenOverloadsShareOneSlotWithoutNotifyingRejectedCallers`. SDK JVM `repeatedOpenAndCloseDeliverOneCancellationAndAllowFreshOpen`. Host `delayedSuccessBlocksDuplicateSubmitAndBackUntilOneResultOnClose`. |
| SDK-01, SDK-02, QA-03 | Wrong rating, invalid selection, changes while Pending, inaccessible state | SDK UI `changedRatingSubmitsOnceAndBackKeepsPendingFormOpen` and `commentWithoutRatingCannotSubmitAndBackCancelsWithoutAttempt` check selection, enabled state and text labels. See [Stage 1 verification](stage-1-verification.md) for additional semantic inspection. |
| SDK-04, SDK-05 | Retry uses the wrong draft, wrong result on exit | SDK JVM `retryUsesCurrentInputAndIgnoresEarlierAttemptCompletion` and `failedCloseReportsOnceAndOldAttemptCannotCompleteNewInteraction`. SDK UI `retryUsesEditedCommentAndDeliversOnlySuccessOnClose`. Host `backBeforeSubmitReportsCancellationWithoutAttempt` and `alwaysFailFailsBothAttemptsThenReportsFailureOnce`. |
| SDK-06 | Unicode boundaries or whole paste rejection regress | JVM `acceptsBoundaryAndRejectsOverflowWithoutChangingDraft`. SDK UI `compositeEmojiFitsAtLimitAndNextEditIsRejected` and `oversizedPasteIsRejectedAndRetryUsesAcceptedPaste`. |
| QA-01 | Simulator timing or main-thread delivery drifts | SDK device `defaultSchedulerDeliversOneResultOnMainLooperAfterDelay`. Airplane mode is historical evidence in the [Stage 2 report](stage-2-verification.md). |
| QA-02, PG-06 | Draft leaks or diagnostics grow without bound | Host JVM `timelineDropsOldestEntriesWithoutResettingCountersOrSequence`. Host `failOnceReplayResetsScenarioAndClearKeepsOutcomeAndHostCount` and `disconnectReplaysAndTimelineOmitsSyntheticDraft`. Source inspection and sampled Logcat support storage and log privacy. |
| QA-04 | SDK requires the Host or ships a test Activity | `:feedback-sdk:assembleDebug` can be run independently. The [Stage 4 report](stage-4-verification.md) records APK and AAR manifest inspection. |
| PG-01, PG-02, PG-07 | Fixture changes or tests bypass the actual integration | SDK JVM `simulatorUsesConfiguredDelayAndAlwaysFailsEachRetry`. The local Host suite launches the real Playground and covers delayed success, always fail, fail once and replay, and cancellation. |
| PG-03, PG-04, PG-05 | Duplicate attempts, timeline order, incorrect counter reset | SDK JVM `diagnosticsTrackAcceptedAttemptsAndIgnoreStaleCompletion`. Host `delayedSuccessBlocksDuplicateSubmitAndBackUntilOneResultOnClose` and `failOnceReplayResetsScenarioAndClearKeepsOutcomeAndHostCount`. |
| HTTP-01, HTTP-02 | Wire format or receipt handling changes, draft becomes uneditable | API integration `statusAndTransportMatrixUsesOneRequestPerAttempt`. Host E2E `slowSuccessShowsPendingAndReturnsOneOutcomeOnClose` and `definitiveHttpFailuresKeepDraftEditableAndReportFailureOnce`. |
| HTTP-03 | Early or automatic retry after 429 | SDK JVM `definitiveFailureAllowsEditAndRateLimitBlocksRetry`. Host E2E `rateLimitRequiresWaitingAndManualRetry`. |
| HTTP-04, HTTP-05 | Duplicate record after response loss, stale completion, duplicate or early result | API integration `ambiguousFixtureResponsesReplayWithoutAnotherWrite`. SDK JVM `uncertainRetryPreservesKeyAndDraftAndIgnoresStaleResult`. Host E2E covers invalid receipt, timeout with Pending and Back, and disconnect with replay. |
| HTTP-06 | Exposed cleartext or draft data, accidental release transport | Host policy test `cleartextPolicyAllowsOnlyConfiguredLoopbackWithoutSendingExternalTraffic`; the HTTP matrix checks redirects and 503 replay. Host fallback test `buildsWithoutHttpCapabilityOfferWorkingLocalFallback` covers the API 23 device path. Release smoke and sampled privacy evidence are recorded in the [Stage 4 report](stage-4-verification.md). |

## Execution evidence

The catalog contains 40 test methods across JVM and instrumentation. The device fallback is conditional.

| Run | Observed result |
| --- | --- |
| `verify.sh --offline --emulator`, JDK 17, SDK Platform 35 | **21/21 JVM PASS** (19 SDK, 2 Host). SDK AAR, Host debug and release APKs, and both test APKs built. Lint reported zero errors and eight warnings. |
| Dedicated API 37 AVD through the same runner | **18 instrumentation PASS** (7 SDK UI and scheduler, 4 local Host, 7 HTTP Host). The runner listed 8 HTTP suite methods including one assumption skip for the API 23 or release fallback. |
| Stage 4 device closure | API 23 debug fallback passed separately. API 35 passed two debug checks and a release launcher smoke. See the [Stage 4 closing pass](stage-4-verification.md#stage-4-closing-pass) for release and sampled diagnostic and Logcat evidence. |

The automated regression uses one dedicated AVD. Additional Android versions, manual IME and clipboard variants, airplane-mode retests, and a broader log audit depend on the change under review. Production backends, remote configuration, analytics, account isolation, process recovery and independently released binary combinations remain future scope.
