# Stage 2 verification

Run with JDK 17, Gradle 8.9, and Android SDK Platform 35. Device results below are from an isolated `Medium_Phone_API_37.0` emulator using synthetic input.

```sh
./gradlew :feedback-sdk:assembleDebug :host-app:assembleDebug \
  :feedback-sdk:testDebugUnitTest :host-app:testDebugUnitTest \
  :feedback-sdk:assembleUiTestAndroidTest :host-app:assembleDebugAndroidTest lintDebug
```

For the device run, set `ANDROID_SERIAL` to the dedicated test emulator and verify its name before installing anything. The commands below assume that `adb` is on PATH and the emulator is ready.

```sh
adb -s "$ANDROID_SERIAL" emu avd name
adb -s "$ANDROID_SERIAL" install -r host-app/build/outputs/apk/debug/host-app-debug.apk
adb -s "$ANDROID_SERIAL" install -r feedback-sdk/build/outputs/apk/androidTest/uiTest/feedback-sdk-uiTest-androidTest.apk
adb -s "$ANDROID_SERIAL" install -r host-app/build/outputs/apk/androidTest/debug/host-app-debug-androidTest.apk
adb -s "$ANDROID_SERIAL" shell am instrument -w dev.mobilesdklab.feedback.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$ANDROID_SERIAL" shell am instrument -w dev.mobilesdklab.host.test/androidx.test.runner.AndroidJUnitRunner
```

## Evidence by criterion

| ID | Result | Evidence |
| --- | --- | --- |
| PG-01 | PASS | Host tests used the default success and 1 s selections, selected the 250 ms and 5 s delays, and confirmed the delay control was absent while the form was open. The scenario is captured on open. SDK JVM tests checked all three configured delays. |
| PG-02 | PASS | Real Host App tests observed success, two failures in Always fail, failure followed by success and a fresh first failure on replay, and cancellation before any attempt. |
| PG-03 | PASS | The Host App test attempted another Submit and Back in Pending, observed one attempt and no callback, and obtained one callback on Close. It measured at least 5 seconds from Submit to observed success with the 5 s preset. SDK tests covered the visible draft, blocked edits, stale and duplicate completions, and exceptions from the diagnostic observer at every event boundary. |
| PG-04 | PASS | The Host App showed live state and counters. Tests found the ordered success timeline from open through callback and both attempt completions in an always-fail run. The SDK event test independently checked the precise event order. |
| PG-05 | PASS | Two consecutive Host App runs showed counters reset per interaction and a running count of two. Clear removed the timeline and kept the setup, last outcome, and host count. Fresh host test runs started from defaults. |
| PG-06 | PASS | The JVM test confirmed a cap of 50, oldest-first eviction, monotonic sequence numbers, and accurate counters after overflow. The Host App test checked that a synthetic draft did not appear in the timeline. The packaged Host APK requests no Internet permission. All four Host App tests also passed on the dedicated API 37 AVD with airplane mode enabled and Wi-Fi off. There was no active default network before or after that run. The original airplane mode, Wi-Fi, and mobile-data settings were restored and verified. |
| PG-07 | PASS | Four Host App instrumentation tests exercised the real launcher, form, simulator, diagnostic controls, and outcomes. SDK instrumentation and both JVM suites passed alongside the Host App tests. |

## Regression and audit notes

- The debug SDK AAR, Host App APK, and both instrumentation APKs built. All 15 JVM tests passed, including the 11 Stage 1 JVM tests. All 6 SDK and 4 Host App instrumentation tests passed on API 37. Lint had no errors and 7 warnings. The packaged SDK and Host App manifests exclude the Compose test Activity.
- Stage 1 keeps the original public SDK entry point, two-value preset enum, and one-second default. The Playground uses a separate scenario overload, simulation preset, and diagnostic observer. Observer exceptions are isolated from form state and terminal result delivery.
- API 23 and 35 device coverage is complete: the 6 SDK and 4 Host App instrumentation tests also passed on fresh `Medium_Phone_API_23` and `Medium_Phone_API_35` emulators. The existing SDK paste tests now inject an in-memory `ClipboardManager`, so they no longer write to the device clipboard. The Stage 2 Host App suite types synthetic text without writing it to the clipboard either.
- Review the three boundaries together during audit. The SDK captures settings on open, the interaction accepts only its current attempt completion, and the host records its terminal event only when the result callback arrives.
