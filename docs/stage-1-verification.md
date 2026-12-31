# Stage 1 verification

The step 6 run used JDK 17, Gradle 8.9, Android SDK Platform 35, and the existing `Medium_Phone_API_37.0` AVD. All inputs were synthetic.

```sh
./gradlew :feedback-sdk:assembleDebug :host-app:assembleDebug :feedback-sdk:testDebugUnitTest --rerun :feedback-sdk:connectedUiTestAndroidTest lintDebug
```

The SDK AAR and Host App APK built in debug and release. The instrumentation APK built in the SDK's `uiTest` variant. The separate SDK build ran only SDK tasks. **11 JVM tests and 6 instrumentation tests passed**. The latter include five Compose form tests and the real scheduler test. Lint completed with no errors and six warnings for dependency updates, plural formatting, and the app icon.

The packaged manifests contain the Compose test Activity only in the instrumentation APK. Both Host APKs contain the host launcher and neither SDK AAR declares an activity or instrumentation.

## Requirements matrix

The matrix contains 12 PASS. PASS means the listed checks produced the expected observations. API 23 and 35 device compatibility and clipboard isolation were closed in the follow-up run described below.

| Requirement | Status | Evidence and observation |
| --- | --- | --- |
| HOST-01 | PASS | Host UI showed the launch action and no prior outcome after a fresh launch. Two rapid taps opened one form. One close returned to the host. |
| SDK-01 | PASS | Host UI and Compose checks showed a blank initial form, a disabled Submit with no rating, a single selected rating, and successful submission with an empty comment. |
| SDK-02 | PASS | Compose verified that the comment field was visible, disabled, and still displayed its nonempty draft while pending. The field exposed no text editing action. The test observed one attempt with the exact draft, visible progress, disabled buttons, no result on Back, and `Submitted` after completion and Close. Host UI also stayed in the form during a rapid double tap and Back key, and separately during an edge Back gesture inside the simulator delay. |
| SDK-03 | PASS | Host UI displayed success. Compose and Host UI checks confirmed the result is delivered once on close. |
| SDK-04 | PASS | Host UI preserved the draft after error and supported Retry. Compose observed the edited retry payload and a single `Submitted` result on close. Host UI returned `Failed` after closing an error via the Back key, an edge gesture, and the Close action in separate interactions. |
| SDK-05 | PASS | Host UI returned `Cancelled` on Back without a rating. Compose observed zero attempts and one cancellation. |
| SDK-06 | PASS | Device Compose tests exercised actual paste on the form. A composite emoji brought the field from 999 to 1,000 grapheme clusters. The next character and a separate 1,001-cluster paste were rejected. The submit and retry snapshots contained the exact accepted text. JVM tests also checked rejection, the stored count, and clearing on close. |
| HOST-02 | PASS | Host UI reported one result per exit, cleared the old outcome on reopening, started a blank form, and preserved the running count. |
| QA-01 | PASS | The device scheduler emitted one callback on the main looper after at least one second. Source inspection and the Host APK permission list showed a local scheduler and no Internet permission. A follow-up ADB-driven Host App walkthrough on the API 37 AVD verified both presets with airplane mode enabled, Wi-Fi off, and no active default network. The failure preset retained the synthetic draft, then Retry succeeded. Closing each completed form produced exactly one additional Submitted result (counts 1 and 2). Original airplane-mode, Wi-Fi and mobile-data settings were restored and verified. |
| QA-02 | PASS | Source review found only an outcome at the host boundary and no comment logging or persistence in either module. A synthetic marker from an actual Host App retry was absent from the sampled app process log and private files. |
| QA-03 | PASS | Device UI hierarchy and Compose checks confirmed rating labels and selected state, named Submit, Retry, and Close actions, and visible progress, error, and success text. |
| QA-04 | PASS | The SDK assembled on its own. Build files and source reference checks showed the host depends on the SDK and the SDK has no host dependency or host class or resource references. |

## Walkthroughs

| Scenario | Status | Device observation |
| --- | --- | --- |
| 1. Change rating and tap Submit twice | PASS | A rapid double tap in the Host App with an empty comment produced `Submitted` and count 1 on Close. The Compose regression test verified one attempt with the final rating of 5 and a nonempty draft that remained visible while pending. |
| 2. Paste a composite emoji at 999 | PASS | Compose showed 999, accepted the full emoji as character 1,000, rejected the following character, and captured the intact payload at Submit. |
| 3. Paste 1,001 then 1,000 on retry | PASS | Compose showed the limit and kept the draft empty after the oversized paste. Retry accepted and sent the 1,000-cluster paste intact. |
| 4. Comment without a rating | PASS | Submit stayed disabled. Back returned `Cancelled` and count 1 in the host. The SDK Compose test observed no attempt. |
| 5. Edit after failure and retry | PASS | Compose observed the same rating with the updated comment. Host smoke confirmed retained input, editable retry, and one `Submitted` result after Close. |
| 6. Exit failed form and reopen | PASS | Host smoke observed `Failed` and count 1, a blank reopened form, and `Cancelled` with count 2 on Back. |

## P1 and P2 follow-up

- P1 layout and IME, PASS. Entered a 16-line comment with the keyboard open, scrolled to Submit, submitted, and observed the keyboard hidden on the success screen.
- P1 Back and duplicate submission, PASS. The host stayed in the form when the Back key or an edge gesture was sent during Pending. The same gesture cancelled Editing and returned Failed after an error in separate interactions. Compose also kept the form in Pending when Back was sent with a deliberately unfinished attempt.
- P1 build compatibility, PASS. Platform 35 builds succeeded, and the instrumentation suites passed on API 23, 35, and 37.
- P2 count and scheduler, PASS. Compose and JVM checks covered the committed draft and count through edits and retry. The scheduler instrumentation test confirmed the real delay, main looper, and one delivery.
- P2 Pending regression test, PASS. In a temporary project copy, hiding the comment field during Pending caused the strengthened test to fail at the field visibility assertion.
- P2 clipboard isolation, PASS. `FeedbackFormUiTest` injects an in-memory `ClipboardManager` through `LocalClipboardManager`, so the Unicode paste tests no longer write to the emulator clipboard. All six SDK instrumentation tests passed on API 23, 35, and 37.
- The first Compose run failed before exercising the form because transitive Espresso called a removed Android 17 API. Pinning Espresso 3.7.0 in the test configuration resolved that failure. No production dependency or behavior change was needed.

## Follow-up closure

The remaining items were closed with JDK 17, Gradle 8.9, and Android SDK Platform 35 using fresh `google_apis` ARM64 emulators for API 23 and API 35 (`Medium_Phone_API_23` and `Medium_Phone_API_35`):

- Built the debug SDK AAR, Host App APK, SDK `uiTest` instrumentation APK, and Host App instrumentation APK.
- Installed the Host App and both instrumentation APKs on each emulator and ran both runners. All 6 SDK instrumentation tests and all 4 Host App tests passed on API 23 and API 35.
- Re-ran the 6 SDK instrumentation tests on `Medium_Phone_API_37.0` with the in-memory clipboard; all passed.
- The 15 JVM tests and `lintDebug` passed (no errors).
