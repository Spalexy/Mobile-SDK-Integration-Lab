# Repository Guidelines

Mobile SDK Integration Lab is a public Android demo for testing how a host application integrates a feedback SDK. Start with one flow. Open the form from the host, select a rating, submit simulated feedback, and return a result to the host.

## Project Structure & Module Organization

Stage 1 steps 1–4 have source code in the modules below. The host currently launches a placeholder. Form integration is step 5.

- `host-app/` owns navigation, feature flags, SDK initialization, and callback handling.
- `feedback-sdk/` owns the public API, Compose form, validation, and submission logic. Keep it independent of host classes.
- `docs/` holds the integration contract, risk matrix, and test scenarios.

In each module, place Kotlin sources in `src/main/kotlin/`, Android resources in `src/main/res/`, and raw fixtures for the demo in `src/main/assets/`. Keep test-only fixtures in the corresponding test source set.

## Build, Test, and Development Commands

Run these commands from the project root with JDK 17 and Android SDK Platform 35. The included Gradle Wrapper pins Gradle 8.9 and validates the distribution SHA-256. The debug builds and SDK JVM tests have been verified. Device checks are pending.

- `./gradlew :feedback-sdk:assembleDebug` builds the SDK AAR.
- `./gradlew :host-app:assembleDebug` builds the debug APK.
- `./gradlew :feedback-sdk:testDebugUnitTest` runs the SDK JVM tests.
- `./gradlew :feedback-sdk:connectedDebugAndroidTest` runs the SDK instrumentation tests on a connected device or emulator.
- `./gradlew lintDebug` checks Android code and resources with Android Lint.

To launch locally, open the root project in Android Studio, select `host-app`, choose an emulator, and click **Run**.

## Coding Style & Naming Conventions

Use Kotlin with four-space indentation and Gradle Kotlin DSL. Use PascalCase for classes and UI composables, camelCase for functions and properties, and snake_case for resource names. Document changes to public SDK methods and callback behavior in `docs/integration-contract.md`.

## Testing Guidelines

Use JUnit for validation and state transitions. Use Compose UI Test for form interactions and host integration. Name tests by condition and outcome, such as `repeatedInitializationDoesNotDuplicateCallbacks`. Cover success, cancellation, and failure at the host boundary. Add a regression test for each fixed integration defect.

## Commits & Pull Requests

Use short, imperative subjects such as `Prevent duplicate feedback callbacks`. In pull requests, describe the affected integration scenario, link relevant issues, and list checks run. Include screenshots for UI changes and flag compatibility risks.

## Public Demo Data

Use synthetic users and feedback. Exclude corporate code, internal endpoints, credentials, and production logs.
