# Stage 7 — SDK versioning and backward compatibility

Stage 7 closes FUT-06. The Feedback SDK is published as an independent, versioned Android AAR. The Host App selects a supported SDK release and declares its own monotonically increasing `versionCode` and `versionName`. Both releases in this stage expose the same public SDK API; `FeedbackSdk.VERSION` reports the version embedded in the selected artifact.

| ID | Acceptance criteria |
| --- | --- |
| REL-01 | The release build produces an independent `feedback-sdk` AAR with the version from `feedbackSdkVersion`. Its manifest declares the SDK package and minimum API without Host activities, services, providers, receivers, or permissions. Its classes contain no Host classes and its `FeedbackSdk.VERSION` matches the selected release version. |
| REL-02 | Releases `1.0.0` and `1.1.0` publish to the local Maven repository under `dev.mobilesdklab:feedback-sdk` with POM, Gradle module metadata, checksums, and aggregate version metadata. A Host build with `useMavenSdk=true` resolves the selected SDK version from local Maven instead of the SDK module and builds the debug Host and test APKs. |
| REL-03 | Host `1.0.0` (`versionCode` 1) and Host `1.1.0` (`versionCode` 2) each build with SDK `1.0.0` and SDK `1.1.0` from local Maven. All four pairs pass the device compatibility check: package `versionName` and `versionCode` match the Host pair, Integration controls shows the selected SDK version, a fresh interaction returns one `Submitted` result, and the initial result count is zero. |
| REL-04 | Update from Host `1.0.0` / SDK `1.0.0` to Host `1.1.0` / SDK `1.1.0` replaces the installed package in place with `adb install -r` and a higher `versionCode`, without uninstalling or using the downgrade flag. The updated package reports the new Host and SDK versions, starts with clean launch state, and completes the compatibility flow. Because the demo persists no draft or settings, in-memory state resets when the process is replaced. |
| REL-05 | Rollback works in both supported shapes. Replacing Host `1.1.0` / SDK `1.1.0` with Host `1.1.0` / SDK `1.0.0` at the same `versionCode` restores the older SDK while keeping the current Host. Replacing Host `1.1.0` / SDK `1.1.0` with Host `1.0.0` / SDK `1.0.0` using `adb install -r -d` downgrades the `versionCode` from 2 to 1. Both packages retain the expected versions and pass the compatibility flow with clean launch state. |

## Compatibility and release rules

- Supported combinations in this stage are Host `1.0.0` and `1.1.0` with SDK `1.0.0` and `1.1.0`. Both SDK versions keep the existing public `FeedbackSdk` overloads, form content API, result types, and callback contract. A Host release must keep its `versionCode` strictly increasing.
- The SDK is embedded into the Host APK at build time. Updating or rolling back the SDK therefore means rebuilding or replacing the Host with the same integration code against the selected Maven artifact, unless the Host release policy states otherwise.
- Local Maven and release verification artifacts are development-only outputs. Publishing outside this repository, signing release APKs for distribution, and store-managed staged rollouts are out of scope.
- `adb install -r -d` permits a local downgrade for verification. Ordinary Android package installation rejects a lower `versionCode`; production rollback policy should account for that constraint.
- Only the local simulator and existing public API are in scope. The compatibility check does not add persistence, schema migration, or recovery of in-memory state across process replacement.
