# Mobile SDK Integration Lab

Mobile SDK Integration Lab is an Android QA portfolio project. It explores how a host app can launch an embedded feedback form and reliably learn how the interaction ended. The demo makes integration defects visible, including duplicate results, lost input after an error, and stale state when the form opens again.

**Status — Stage 1 implemented and verified on Android API 37.** The Host App launches the Feedback SDK form and displays the latest outcome and a running result count. The debug AAR, host APK, and instrumentation APK build on JDK 17 with Android SDK Platform 35. All 12 Stage 1 requirements passed, with 11 JVM tests and 6 instrumented tests passing. Device checks on API 23 and 35 and test clipboard isolation remain open. See the [verification report](docs/stage-1-verification.md) for evidence and limitations.

## Demo flow

Choose a submission preset in the Host App, open the form, select one rating from 1 to 5, optionally add a comment of up to 1,000 characters, and submit. The SDK shows progress and the simulated outcome. After the form closes, the host displays the result for that interaction. **Fail once, then succeed** resets for each form opening.

| Component | Responsibility |
| --- | --- |
| `host-app` | Initialize the SDK, provide the entry point, manage navigation, and display the outcome. |
| `feedback-sdk` | Present the form, validate input, run the simulation, and report the outcome to the host. |

The Android stack uses Kotlin, Jetpack Compose, and Gradle Kotlin DSL. All examples use original demo code and synthetic data. Keep corporate materials, real endpoints, credentials, and production logs out of the project.

## Build and check

Use JDK 17 and Android SDK Platform 35. The included Gradle Wrapper pins Gradle 8.9 and validates the distribution against its configured SHA-256 checksum.

```sh
./gradlew --version
./gradlew :feedback-sdk:assembleDebug :host-app:assembleDebug
./gradlew :feedback-sdk:testDebugUnitTest
./gradlew :feedback-sdk:connectedUiTestAndroidTest
```

The last command requires a connected Android device or emulator and uses the SDK's dedicated `uiTest` build type. See the [integration contract](docs/integration-contract.md) for emulator checks.

## Scope by stage

| Stage | Deliverable |
| --- | --- |
| 0 | Requirements, integration design, and risk-based QA planning. |
| 1 | Android host and SDK with local success, cancellation, and failure paths. |
| 2 | Integration Playground for selecting demo scenarios interactively. |
| 3 | Detailed QA scenarios linked to the requirement IDs. |
| 4–9 | Candidate extensions covering external integrations, state recovery, and release compatibility. |

See the [draft requirements and acceptance criteria](docs/requirements.md) for the Stage 1 baseline, working assumptions, and later risks.
