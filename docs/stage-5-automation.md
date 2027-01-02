# Stage 5 — Regression automation

Run fast checks before device checks. The JVM suite owns boundary values, state transitions and the HTTP response matrix. Device tests own Compose behavior, Android scheduling and policy, and actual Host integration. Keep one direct test per failure mode where possible and use the real Host path for risks that cross the SDK boundary.

## Run the suites

Use JDK 17, Android SDK Platform 35 and Python 3 (standard library only). The default run checks the instrumentation gate offline, assembles SDK and Host artifacts, runs JVM tests and checks Lint.

```sh
bash scripts/verify.sh
bash scripts/verify.sh --offline
```

For instrumentation, boot a dedicated test AVD and confirm its serial and name. The runner checks both, installs only on that serial, and runs the SDK, local Host, HTTP Host, mobile integration and multi-task access suites in separate instrumentation calls. It leaves the selected AVD running and does not change its network settings.

```sh
bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
```

On API 23 the HTTP suite is replaced by the local fallback smoke. The runner validates raw AndroidJUnitRunner events against an explicit test catalog and fails closed if a required test or suite does not provide a complete, consistent result. Allow the test AVD to settle before repeating the run. A build success or APK install alone is insufficient device evidence.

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


## P1-03 instrumentation gate follow-up

The old runner could accept a positive JUnit `OK (N tests)` summary even when a test was skipped or the expected catalog was incomplete. On API 37 debug the raw runner reports a skipped fallback as part of `OK (N tests)`; the summary is not a PASS count.

`scripts/instrumentation_gate.py` holds the expected fully qualified class/method IDs and selection for each instrumentation group and build. The same catalog defines the plan and per-group validation. The runner uses `am instrument -w -r`, requires a unique START and matching terminal event for each expected ID, validates current/numtests and runner ID, fails on missing, unexpected, duplicate, incomplete or out-of-order results, and requires a successful terminal instrumentation code and consistent JUnit summary. Error/failure/ignore codes and unexpected assumption skips fail the gate. A final aggregate accepts only the complete validated transcript of all five groups; neither an omitted group nor a positive summary alone can yield PASS.

| API / build | SDK uiTest | Local debug | HTTP debug | Mobile debug | Access debug | Expected total |
| --- | ---: | ---: | --- | ---: | ---: | --- |
| API 23 | 7 PASS | 4 PASS | 1 PASS (fallback only) | 7 PASS | 12 PASS | 31 PASS, 0 SKIP |
| API 24+ | 7 PASS | 4 PASS | 8 PASS, 1 expected SKIP | 7 PASS | 12 PASS | 38 PASS, 1 SKIP |

The only allowed skip is an assumption violation for `HttpPlaygroundTest#buildsWithoutHttpCapabilityOfferWorkingLocalFallback` in the API 24+ debug group, where loopback HTTP is available. It is required to PASS on API 23 instead. Release compatibility instrumentation is a separate gate in `verify-release.sh`, not part of these counts. The verifier continues to use the existing dedicated AVD serial/name checks; release APK assembly is not release instrumentation.

The offline gate tests run automatically before Gradle in `verify.sh`, or standalone:

```sh
python3 -B scripts/test_instrumentation_gate.py
```

These tests exercise exact IDs and per-test statuses, absent/duplicate/unknown tests, missing or conflicting terminal data, incorrect counts, unexpected skips, error/failure/ignore codes, process crashes, inconsistent or missing whole-group proof, and the API 23/35/37 catalog. Update the catalog and corresponding tests deliberately when instrumentation methods change. The table describes the current required results (including the later compact-viewport and deep-link destination tests), not observed device execution. The initial P1-03 run below used the earlier five-test mobile group.


Observed follow-up execution on the dedicated API 37 AVD:

- `python3 -B scripts/test_instrumentation_gate.py`: **23 PASS, 0 FAIL**.
- `bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0`: exit 0 with all five group transcripts validated; **35 device PASS, 1 expected SKIP, 0 FAIL** (7 SDK, 4 local, 8 HTTP + 1 skip, 5 mobile, 11 access).
- Gradle JVM XML: **29 PASS, 0 FAIL, 0 SKIP** (25 SDK, 4 Host); SDK debug AAR, Host debug/release APKs and both instrumentation APKs assembled. Lint: **0 errors, 11 warnings**.
- The current raw HTTP transcript's nine exact IDs/statuses match the prior independent P1-02 Gradle XML (8 PASS, 1 SKIP). This is cross-check evidence from separate runs; a fresh standard full Host XML run was not performed here.
- An initial development run showed why aggregate validation also matters: adb consumed the remaining suite-list input, so only SDK completed before the provisional static total printed. That result is not counted. Isolating adb input and making the aggregate require the complete validated transcript fixed the issue; the offline missing-group negative test now fails closed. The later run interrupted by Mac disconnect is likewise not counted; the final complete run above is the evidence.

API 23 and 35 policy plans were checked offline; their device suites and the release matrix were not rerun in this follow-up.


The later [compact-viewport follow-up](stage-3-qa-scenarios.md#compact-viewport-follow-up-qa-03--pg-04--tc-19--tc-27) added the sixth mobile case to the catalog. Its final full API 37 run validated **36 device PASS, 1 expected SKIP, 0 FAIL**, 29 JVM PASS, and 23 offline gate tests PASS. The previous failed attempts were rejected, not counted as passes.


The [closing mobile integration review follow-up](stage-6-verification.md#closing-review-follow-up--deep-link-destination-and-legacy-test-navigation) added a seventh mobile test and a twelfth Access test. Complete gate results on dedicated emulators: **API 23: 31 PASS / 0 SKIP / 0 FAIL; API 35 and 37: 38 PASS / 1 expected SKIP / 0 FAIL each**. API 23 used only the local HTTP fallback as expected; the API 35/37 debug HTTP fallback was skipped by its existing API-specific assumption. All groups' exact transcripts were validated, and earlier failed or interrupted attempts were not counted.
