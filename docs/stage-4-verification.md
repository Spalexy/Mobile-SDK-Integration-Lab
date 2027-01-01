# Stage 4 verification

Scope and expected behavior are defined in the [Stage 4 requirements](stage-4-requirements.md). Use synthetic feedback and a dedicated test emulator.

## Executed checks

The offline Gradle pass built the SDK debug AAR, both Host App APKs and the Host App test APK. All 20 JVM tests passed, including four new tests. Lint reported zero errors and eight warnings, including the expected API 24 minimum for the debug network security configuration. The Host App offers HTTP only where Android applies that configuration.

| Requirement | Observed evidence | Remaining device coverage |
| --- | --- | --- |
| HTTP-01 | `LoopbackFeedbackTest.statusAndTransportMatrixUsesOneRequestPerAttempt` captured the POST path, body and header at MockWebServer. The client recognized the canonical success and delayed success responses. | Host receipt replay verified separately below; slow success in Host UI remains planned. |
| HTTP-02 | The same matrix distinguished 400, 401 and 500 with one request per attempt. `definitiveFailureAllowsEditAndRateLimitBlocksRetry` verified edits and a fresh key after rejection. | Inspect failure messages and edit/retry behavior on device. |
| HTTP-03 | The matrix checked valid and unsupported Retry-After values. The state test verified that an immediate retry is blocked while the draft remains editable. | Observe Retry re-enable after two seconds and submit manually. |
| HTTP-04 | The matrix exercised timeout, disconnect and invalid JSON. `FeedbackFixturesTest.ambiguousFixtureResponsesReplayWithoutAnotherWrite` used the debug dispatcher's policy over real sockets and measured one write for each pair of requests. The SDK state test verified locked edits, identical replay key and payload, and stale-result rejection. | Both HTTP Host App cases passed on API 37 (invalid receipt and timeout after record, then replay). Connection-loss UI case remains planned. |
| HTTP-05 | `uncertainRetryPreservesKeyAndDraftAndIgnoresStaleResult` exercised Pending gating, stale completion and one terminal result on close. The existing SDK and Host JVM suites also passed. | API 37 `pendingTimeoutBlocksDuplicateTapAndBackThenRetriesSameDraft` passed: one accepted attempt before Retry, Back/duplicate blocked, one terminal result after Close. |
| HTTP-06 | The matrix checked that the client returns without following a redirect or automatically retrying HTTP 503. APK inspection found INTERNET and the 127.0.0.1 exception only in the debug Host App, with cleartext denied by default. The SDK AAR and both Host APKs had no test Activity declaration. Source inspection found typed diagnostics without draft content or keys and an in-memory fixture ledger. | API 37 loopback HTTP succeeded. Explicit device checks for denied non-loopback traffic and sampled diagnostic/log privacy remain planned. |

Stage 2 local offline behavior and API 23/35/37 coverage are [historical evidence](stage-2-verification.md). The current pass reran JVM coverage for the local simulator. The initial Stage 4 device run was blocked by ADB and launch processes were stopped.

## API 37 follow-up — 2027-01-01

After the Mac connection was restored, installed the existing debug Host APK and its instrumentation APK on the isolated `Medium_Phone_API_37.0` AVD, started in read-only mode without saving a snapshot. The first combined runner returned `Process crashed` (instrumentation code 0, no tests reported); this attempt is not counted as PASS. Crash cause was not established. A subsequent run after boot/installation settling split the classes and produced:

| Suite | Result | Evidence |
| --- | --- | --- |
| `HttpPlaygroundTest` | **2/2 PASS** | `invalidReceiptKeepsDraftAndReplayReportsOneResult` and `pendingTimeoutBlocksDuplicateTapAndBackThenRetriesSameDraft`; actual debug Host App and loopback server, uncertain result, retained draft, Retry, one terminal callback. `OK (2 tests)`, 14.505 s. |
| `PlaygroundTest` | **4/4 PASS** | Local-mode regression including success, failure/retry, replay/reset and cancellation. `OK (4 tests)`, 27.288 s. |

The dedicated AVD was stopped after each attempt; no other device was targeted. No rebuild or additional JVM run was required. These six tests establish the actual debug Host paths on API 37 and do not constitute a full new device matrix. The other HTTP response types are covered by the JVM/MockWebServer tests; their individual Host UI walkthroughs, diagnostic/log privacy, external network rejection, SDK-only instrumentation and other API levels were not rerun. Real network backend and auth remain out of scope.

## Reproduce

```sh
./gradlew --offline :feedback-sdk:assembleDebug :host-app:assembleDebug \
  :host-app:assembleRelease :feedback-sdk:testDebugUnitTest \
  :host-app:testDebugUnitTest :host-app:assembleDebugAndroidTest lintDebug
```

For an initial dependency download, omit `--offline`. Select your dedicated API 37 test emulator, confirm its identity, and install the two built debug APKs. Replace `SDK_TEST_SERIAL` with its actual serial.

```sh
adb -s SDK_TEST_SERIAL install -r host-app/build/outputs/apk/debug/host-app-debug.apk
adb -s SDK_TEST_SERIAL install -r host-app/build/outputs/apk/androidTest/debug/host-app-debug-androidTest.apk
adb -s SDK_TEST_SERIAL shell am instrument -w \
  -e class dev.mobilesdklab.host.HttpPlaygroundTest,dev.mobilesdklab.host.PlaygroundTest \
  dev.mobilesdklab.host.test/androidx.test.runner.AndroidJUnitRunner
```

For a manual pass, use the debug Host App's HTTP scenario picker. Run 200 and slow success, try 400/401/500 and change the draft, then confirm the 429 retry window. For timeout, invalid JSON and disconnect, verify that the draft is visible and locked. Retry and close once. Inspect the timing, attempt count and terminal callback in the timeline. Switch back to Local simulator and submit a fresh interaction to check that the previous outcome and draft do not carry over.
