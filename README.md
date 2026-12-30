# Mobile SDK Integration Lab

Mobile SDK Integration Lab is an Android QA portfolio project. It explores how a host app can launch an embedded feedback form and reliably learn how the interaction ended. The demo makes integration defects visible, including duplicate results, lost input after an error, and stale state when the form opens again.

**Status — Stage 1, steps 1–4.** The project has an Android scaffold, the SDK API and state model, a Compose form, and a local simulator. The host still shows a placeholder. Connecting the form to the host is step 5. The debug AAR, host APK, and instrumentation APK build on JDK 17 with Android SDK Platform 35. SDK JVM tests pass. Device checks are pending.

## Planned demo flow

Open the form from the host app, select one rating from 1 to 5, optionally add a comment of up to 1,000 characters, and submit. The SDK shows progress and the simulated outcome. After the form closes, the host displays the result for that interaction. A controlled failure lets a reviewer try again or leave the form.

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
./gradlew :feedback-sdk:connectedDebugAndroidTest
```

The last command requires a connected Android device or emulator. See the [integration contract](docs/integration-contract.md) for emulator checks.

## Scope by stage

| Stage | Deliverable |
| --- | --- |
| 0 | Requirements, integration design, and risk-based QA planning. |
| 1 | Android host and SDK with local success, cancellation, and failure paths. |
| 2 | Integration Playground for selecting demo scenarios interactively. |
| 3 | Detailed QA scenarios linked to the requirement IDs. |
| 4–9 | Candidate extensions covering external integrations, state recovery, and release compatibility. |

See the [draft requirements and acceptance criteria](docs/requirements.md) for the Stage 1 baseline, working assumptions, and later risks.
