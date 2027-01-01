# Stage 7 verification

The [versioning and compatibility requirements](stage-7-requirements.md) define REL-01 through REL-05. The checks below used JDK 17, Gradle 8.9, Android SDK Platform 35, the existing debug signing key, and the dedicated `Medium_Phone_API_37.0` AVD. All inputs were synthetic, and local Maven and matrix outputs stay untracked.

## Independent SDK artifacts and publication

`scripts/verify-release.sh` publishes both releases to `local-maven`:

- `dev.mobilesdklab:feedback-sdk:1.0.0`
- `dev.mobilesdklab:feedback-sdk:1.1.0`

Each version produced an AAR, POM, Gradle module metadata, checksums, and aggregate `maven-metadata.xml`. The script inspected each AAR directly. Both manifests declared only `package="dev.mobilesdklab.feedback"` and `minSdkVersion="23"` with no activity, service, receiver, provider, or permission. Each `classes.jar` contained `dev.mobilesdklab.feedback.FeedbackSdk` and no `dev.mobilesdklab.host` classes. The embedded `FeedbackSdk.VERSION` / `BuildConfig` value matched the selected release version.

With `-PuseMavenSdk=true`, Gradle dependency resolution reported `dev.mobilesdklab:feedback-sdk:1.1.0` and no `project :feedback-sdk` dependency. The four Host matrix builds compiled and packaged debug Host and test APKs from the published AARs under `build/release-matrix/`.

The same source tree builds both SDK versions; they share the public API and differ in their embedded version, so this pass verifies independent Maven resolution, version reporting, and the tested Host integration behavior rather than an older historical API implementation.

## Compatibility matrix — API 37

Each clean-installed pair ran `ReleaseCompatibilityTest.bundledSdkVersionOpensFormAndReturnsOneSubmittedResult`. The test checked the installed package `versionName` and `versionCode`, zero initial results, the SDK version in Integration controls, and one `Submitted` result with one attempt and one callback after Close.

| Host | `versionCode` | SDK | Result | Instrumentation time |
| --- | ---: | --- | --- | ---: |
| 1.0.0 | 1 | 1.0.0 | PASS — `OK (1 test)` | 6.1 s |
| 1.0.0 | 1 | 1.1.0 | PASS — `OK (1 test)` | 5.3 s |
| 1.1.0 | 2 | 1.0.0 | PASS — `OK (1 test)` | 3.7 s |
| 1.1.0 | 2 | 1.1.0 | PASS — `OK (1 test)` | 3.4 s |

## Update and rollback — API 37

The same runner kept the app package in place across installs and verified package and SDK versions after each replacement. Each step began from the previous installed package without clearing app data.

| Step | Install action | Verified state | Result |
| --- | --- | --- | --- |
| Baseline install | Fresh `adb install` of Host 1.0.0 / SDK 1.0.0 | Host 1.0.0, code 1, SDK 1.0.0, clean state, flow passes | PASS — 3.5 s |
| Update | `adb install -r` of Host 1.1.0 / SDK 1.1.0 | Host 1.1.0, code 2, SDK 1.1.0, clean state, flow passes | PASS — 3.7 s |
| SDK rollback | `adb install -r` of Host 1.1.0 / SDK 1.0.0 at the same code 2 | Host 1.1.0, code 2, SDK 1.0.0, flow passes | PASS — 3.5 s |
| SDK re-upgrade | `adb install -r` of Host 1.1.0 / SDK 1.1.0 | Host 1.1.0, code 2, SDK 1.1.0, flow passes | PASS — 3.5 s |
| Host and SDK rollback | `adb install -r -d` of Host 1.0.0 / SDK 1.0.0 | Host 1.0.0, code 1, SDK 1.0.0, flow passes | PASS — 3.5 s |

The update required no uninstall or downgrade flag because the Host `versionCode` increased from 1 to 2. The full rollback required `-d` because Android rejects installing a lower `versionCode` otherwise. Replacing the package started a clean app process, so the in-memory result count and controls returned to defaults; no persisted draft or settings migration is part of this demo.

## Regression and workspace checks

`bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0` also passed on the same AVD after the release pass. It built the default project-dependency Host and SDK artifacts and reported:

- **25 JVM tests PASS**: 21 SDK and 4 Host.
- **24 instrumentation tests PASS**: 7 SDK, 4 local Host, 8 HTTP Host, and 5 Stage 6 mobile integration tests.
- **Android Lint**: zero errors; 11 warnings across SDK and Host. No new release-blocking lint error was reported.

## Limits

- Device execution in this pass was limited to API 37. API 23/35 behavior was not rerun for these Gradle and version changes.
- Update and rollback used debug-signed APKs and `adb`, not a store rollout, signing-key rotation, or staged rollout. Release APK signing and external distribution remain out of scope.
- The matrix resolves both SDK releases from local Maven. Publishing to a remote repository was not performed.
- The project has no persistent user data. Update and rollback checks confirm clean launch and compatible result handling; they do not claim data migration or state restoration.

## Reproduce

```sh
bash scripts/verify-release.sh --offline
bash scripts/verify-release.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
```

Use the serial and name of your dedicated AVD. To publish one SDK release directly:

```sh
./gradlew :feedback-sdk:publishReleasePublicationToLocalRepository -PfeedbackSdkVersion=1.0.0
./gradlew :feedback-sdk:publishReleasePublicationToLocalRepository -PfeedbackSdkVersion=1.1.0
```

To build one Host pair against local Maven:

```sh
./gradlew :host-app:assembleDebug :host-app:assembleDebugAndroidTest \
  -PuseMavenSdk=true -PfeedbackSdkVersion=1.0.0 \
  -PhostVersionCode=1 -PhostVersionName=1.0.0
```
