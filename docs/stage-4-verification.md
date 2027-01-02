# Stage 4 verification

Scope and expected behavior are defined in the [Stage 4 requirements](stage-4-requirements.md). Use synthetic feedback and a dedicated test emulator.

## Executed checks

The offline Gradle pass built the SDK debug AAR, both Host App APKs and the Host App test APK. All 20 JVM tests passed, including four new tests. Lint reported zero errors and eight warnings, including the expected API 24 minimum for the debug network security configuration. The Host App offers HTTP only where Android applies that configuration.

| Requirement | Initial observed evidence | Initial remaining device coverage |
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

## Stage 4 closing pass

The offline Gradle pass rebuilt both Host variants, the SDK AAR and the Host/SDK test APKs. All 20 JVM tests passed. Android Lint reported zero errors and eight warnings. Both APK manifests were inspected directly. The release APK had no INTERNET permission or loopback configuration. The debug APK denied cleartext by default and allowed only `127.0.0.1`.

On API 37 the added scenarios covered slow success, retry after HTTP 429, disconnect after record, and local policy queries for loopback and two non-loopback hosts. The policy test made no external requests. The disconnect test checked a synthetic draft was absent from the expanded timeline. A snapshot of emulator Logcat after the run contained no occurrence of that marker. This was a sampled device check. The SDK diagnostics contract and fixture storage were also inspected in source.

The first added Host HTTP run failed its definitive error case. A second run identified the cause. Resource merging gave the Host fixture labels precedence over SDK messages with the same resource names. The SDK HTTP strings now use the `feedback_http_` prefix. The corrected API 37 test passed through all three responses, verified the edited payload remained in the form after Retry, and observed one Failed outcome per close. One intervening runner crash produced no result. The failing and crashed runs are excluded from PASS totals. On the diagnostic run the unchanged local Host suite passed 4/4, and the SDK form and scheduler suites passed 7/7.

API 35 passed two debug checks for slow success and the Android cleartext policy. A temporary release APK signed with the local debug key passed a separate launcher smoke on API 35. In the ordinary UI, the HTTP option was absent and local submission produced one `Submitted` result. The two release instrumentation launches reported a runner crash, so release evidence comes from the launcher smoke and APK inspection.

The dedicated API 23 AVD also passed the targeted local fallback test. The debug build exposed no HTTP mode and one local submission reached the Host as `Submitted`. Across these runs, HTTP-01 through HTTP-06 have device and supporting JVM or artifact evidence. The Stage 4 gate is closed.

## P1-02 receipt validation follow-up — 2027-01-02

HTTP 200 receipt validation now accepts only the literal JSON object `{"status":"accepted"}` with optional RFC 8259 JSON whitespace (U+0020, U+0009, U+000A, U+000D) around the object and between tokens. Kotlin `trim()` previously accepted leading or trailing U+00A0 and U+000B as valid JSON whitespace. The bounded read still rejects responses of 64 bytes or more before decoding, and the decoding of all other HTTP status codes is unchanged. The receipt rule and size bound are now explicit in the [Stage 4 wire contract](stage-4-requirements.md).

The regression checks cover:

- `LoopbackFeedbackTest.canonicalReceiptAndJsonWhitespaceAreAccepted`: canonical receipt, all four allowed whitespace characters around and between tokens, and a 63-byte body PASS.
- `LoopbackFeedbackTest.invalidReceiptsReturnUncertain`: U+00A0 and U+000B at the edges and inside, trailing data, an extra member, malformed and truncated JSON, wrong status and case, empty and whitespace-only bodies, and a 64-byte response all return `Uncertain`.
- `LoopbackFeedbackTest.nonJsonWhitespaceReceiptLeadsToUncertainRetryAndSingleSubmittedOnClose`: real HTTP responses drive the interaction through `Uncertain` to a locked draft, rejected edits, retry with the identical key and payload, ignored stale completion, no host outcome before Close, and one `Submitted` on Close.
- Host HTTP fixture `invalid-whitespace-receipt` and `HttpPlaygroundTest.nonJsonWhitespaceReceiptKeepsPayloadLockedUntilRetryAndClose` verify the same uncertain-to-retry path in the debug Host UI without an early `Submitted`.

Actual execution on the existing dedicated `Medium_Phone_API_37.0` AVD (`emulator-5554`, API 37): the debug Host APK and instrumentation APK installed, and `dev.mobilesdklab.host.HttpPlaygroundTest` reported **8 PASS, 0 FAIL, 1 expected SKIP** (9 tests reported by the runner, 31.248 s). The fallback test is not applicable to this debug API 37 build; an independent Gradle rerun confirmed 9 XML test cases, 8 PASS and 1 SKIP (31.359 s). This includes the new receipt test and all existing HTTP Host scenarios; no other AVD or SDK instrumentation suite was rerun.

Offline Gradle verification reported **29 JVM PASS, 0 FAIL, 0 SKIP** (25 SDK tests including all 6 `LoopbackFeedbackTest` cases; 4 Host tests including `FeedbackFixturesTest`). SDK debug AAR, Host debug APK and Host debug instrumentation APK assembled. `lintDebug` reported **0 errors, 11 warnings** (4 SDK, 7 Host; existing dependency, plural-string, network-security API level and application-icon notices).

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
