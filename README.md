# Mobile SDK Integration Lab

Mobile SDK Integration Lab is an Android QA portfolio project. It explores how a host app can launch an embedded feedback form and reliably learn how the interaction ended. The demo makes integration defects visible, including duplicate results, lost input after an error, and stale state when the form opens again.

**Status — Stage 8 CI.** The local quality and release profiles passed. The GitHub Actions configuration is ready for its first hosted run. See the [CI contract and verification](docs/stage-8-ci.md).

**Stage 7 SDK versioning.** The Feedback SDK publishes independently to local Maven as `dev.mobilesdklab:feedback-sdk:1.0.0` and `1.1.0`. Release `1.0.0` is a checksum-locked baseline snapshot; `1.1.0` adds the backward-compatible `openWithInitialRating` API while keeping all `1.0.0` public declarations. All four Host/SDK version pairs passed on API 37, along with in-place Host update, SDK rollback and full rollback; the standard Host instrumentation task also runs without extra arguments. **Integration controls** shows the embedded SDK version. See the [versioning requirements](docs/stage-7-requirements.md) and [verification report](docs/stage-7-verification.md).

**Stage 6 mobile integration.** Open **Integration controls** to change the feature flag fixture, switch synthetic users, or inspect analytics. The demo supports a versioned custom deep link, shares one live form and access state across rotation and multiple tasks in the same process, preserves access policy even when the last Activity is destroyed, and keeps the form and independently scrollable diagnostic controls reachable in compact viewports. Integration controls visibility is scoped to each task; an accepted new warm link shows the form in the receiving Activity. The latest API 37 run recorded 29 JVM PASS, 38 device PASS and 1 expected SKIP; an earlier run covered process death. See the [mobile contract](docs/stage-6-requirements.md) and [verification report](docs/stage-6-verification.md).

**Stage 5 regression automation.** The runner checks raw instrumentation test IDs, distinguishes PASS from the one API-specific SKIP, and rejects incomplete suites. Run `bash scripts/verify.sh` for offline gate tests, build, JVM and lint checks, or select a dedicated emulator for device coverage. See the [automation guide and traceability matrix](docs/stage-5-automation.md).

**Stage 4 Loopback HTTP.** The debug Host App exercises actual HTTP, errors and replay against an embedded loopback fixture. The closing pass covers HTTP-01 through HTTP-06. See the [HTTP contract](docs/stage-4-requirements.md) and [verification report](docs/stage-4-verification.md).

**Stage 3 QA scenario design.** [Risk-based scenarios and requirements traceability](docs/stage-3-qa-scenarios.md) map 19 acceptance criteria to historical evidence and additional planned checks. The Stage 3 follow-up passed 16 JVM tests and three targeted instrumentation tests on API 37. See the [follow-up results](docs/stage-3-qa-scenarios.md#recorded-evidence-and-release-gate). Stage 2 Integration Playground: All seven Stage 2 criteria passed on API 37. All 15 JVM tests and 10 instrumentation tests passed, and both instrumentation suites also passed on API 23 and API 35. The four Host App tests also passed in airplane mode. The SDK paste tests use an in-memory clipboard and do not write to the device clipboard. See the [Stage 2 verification report](docs/stage-2-verification.md).

## Demo flow

Choose **Always succeed**, **Always fail**, or **Fail once, then succeed** and a delay of **250 ms**, **1 s**, or **5 s**. Open the form, select a rating from 1 to 5, and optionally add a comment of up to 1,000 characters. Close before submitting to see cancellation, or submit and inspect the live state and attempt count. **Show timeline** expands event details. On close, the host records the result and updates its running count. Reopen to replay the same setup or clear the last timeline with **Clear diagnostics**.

On Android API 24 or later, run the **debug** Host App, scroll to **Transport**, and select **Loopback HTTP (debug)**. Pick an HTTP scenario and open a new form. Use a synthetic rating and comment. **Timeout after record**, **Connection lost after record**, and **Invalid JSON after record** let you retry the same draft after the server accepted it without a usable receipt. In **429 Rate limited once**, wait for Retry to re-enable. Choose **Local simulator** to return to the original offline flow.

| Component | Responsibility |
| --- | --- |
| `host-app` | Initialize the SDK, provide the entry point, manage navigation, and display the outcome. |
| `feedback-sdk` | Present the form, validate input, submit over the selected transport, and report the outcome. |

The Android stack uses Kotlin, Jetpack Compose, and Gradle Kotlin DSL. All examples use original demo code and synthetic data. Keep corporate materials, real endpoints, credentials, and production logs out of the project.

## Build and check

Run the [Stage 8 quality gate](docs/stage-8-ci.md) with `bash scripts/ci.sh checks --offline`. The CI workflow also checks a release candidate on a dedicated API 35 runner for changes to main. The first hosted run is pending.

Use JDK 17, Android SDK Platform 35 and Python 3 for the instrumentation gate (standard library only). The included Gradle Wrapper pins Gradle 8.9 and validates the distribution against its configured SHA-256 checksum.

```sh
./gradlew --version
./gradlew :feedback-sdk:assembleDebug :host-app:assembleDebug
./gradlew :feedback-sdk:testDebugUnitTest :host-app:testDebugUnitTest lintDebug
bash scripts/verify.sh
bash scripts/verify-release.sh
```

`scripts/verify-release.sh` publishes SDK releases to the local Maven directory, validates the AAR, and builds the Host/SDK compatibility matrix. Add `--emulator SERIAL AVD_NAME` to run the matrix and update/rollback checks on a dedicated test AVD. For a device run, follow the [Stage 5 automation guide](docs/stage-5-automation.md). The latest complete device gates passed on API 23 (31 PASS, 0 SKIP) and API 35/37 (38 PASS, 1 expected SKIP per API). The SDK suite uses the dedicated `uiTest` build type and the Host suite launches the actual app.

## Scope by stage

| Stage | Deliverable |
| --- | --- |
| 0 | Requirements, integration design, and risk-based QA planning. |
| 1 | Android host and SDK with local success, cancellation, and failure paths. |
| 2 | Integration Playground for selecting demo scenarios interactively. |
| 3 | [Risk-based QA scenarios and requirement traceability](docs/stage-3-qa-scenarios.md). |
| 4 | [Loopback HTTP and failure recovery](docs/stage-4-requirements.md). |
| 5 | [Risk-based regression automation](docs/stage-5-automation.md). |
| 6 | [Deep links, feature availability, sessions, lifecycle and analytics](docs/stage-6-requirements.md). |
| 7 | [Independent versioned AAR, local Maven, compatibility matrix, update and rollback](docs/stage-7-requirements.md). |
| 8 | [CI, quality gates, and temporary release evidence](docs/stage-8-ci.md). |
| 9 | Further roadmap work. |

See the [draft requirements and acceptance criteria](docs/requirements.md) for the Stage 1 baseline, working assumptions, and later risks.
