# Stage 7 verification

The [versioning and compatibility requirements](stage-7-requirements.md) define REL-01 through REL-05. The checks below used JDK 17, Gradle 8.9, Android SDK Platform 35, the existing debug signing key, and the dedicated `Medium_Phone_API_37.0` AVD. All inputs were synthetic, and local Maven and matrix outputs stay untracked.

## Independent SDK artifacts and publication

`scripts/verify-release.sh` first verified the files listed in the frozen baseline’s `SHA256SUMS`, then published both releases to `local-maven`:

- `dev.mobilesdklab:feedback-sdk:1.0.0` from the frozen baseline snapshot.
- `dev.mobilesdklab:feedback-sdk:1.1.0` from the current `feedback-sdk/` source.

Each version produced an AAR, POM, Gradle module metadata, md5/sha1/sha256/sha512 checksums, and aggregate `maven-metadata.xml`. The script validated every artifact and metadata checksum, POM group/artifact/version and `aar` packaging, Gradle module group/module/version and artifact file name, and aggregate metadata listing both `1.0.0` and `1.1.0`. It inspected each AAR directly: both manifests declared `package="dev.mobilesdklab.feedback"` and `minSdkVersion="23"` with no application, activity, service, receiver, provider, or permission. Each `classes.jar` contained `dev.mobilesdklab.feedback.FeedbackSdk` and no `dev.mobilesdklab.host` classes. The embedded `FeedbackSdk.VERSION` / `BuildConfig` value matched the selected release version.

The `1.0.0` baseline is a separate frozen source snapshot; `1.1.0` adds the public `FeedbackSdk.openWithInitialRating` method. The script compares each class declaration and each public member declaration with its owner and JVM descriptor. It also checks that `FeedbackSdk.openWithInitialRating` is absent from `1.0.0` and present in `1.1.0`. The `1.1.0` SDK unit test also covered seeding the initial rating, rejecting values outside 1–5, preserving one active slot, and clearing the rating on close.

`settings.gradle.kts` content filters make `LocalMaven` the only repository that accepts group `dev.mobilesdklab`, while `google` and `mavenCentral` exclude that group. With `-PuseMavenSdk=true`, Gradle dependency resolution reported `dev.mobilesdklab:feedback-sdk:1.1.0` and no `project :feedback-sdk` dependency. The four Host matrix builds compiled and packaged debug Host and test APKs from the published AARs under `build/release-matrix/`.

## JVM ABI follow-up

The offline release gate validated both AARs and built all four Host combinations. `bash scripts/test-jvm-abi.sh` accepted a fixture with an additive method. It rejected removal of `Owner.shared(String)` even when `Other.shared(String)` still had the identical declaration and JVM descriptor and `Owner` had another overload.

The gate compiled `LegacySdkProbe.java` once using `classes.jar` from the frozen `1.0.0` AAR. It ran the same class files on JDK 17 first with SDK `1.0.0`, then with SDK `1.1.0` as the sole SDK artifact on the runtime classpath. The probe verified where its SDK classes were loaded from and exercised the legacy open, single active slot, abandon, and reopen behavior. This is JVM linkage and behavior evidence for the exercised calls. The Android matrix below records earlier device runs. The Host matrix itself recompiles each combination and the JVM probe does not cover Android rendering or DEX runtime linkage.

## Compatibility matrix — API 37

Each clean-installed pair ran `ReleaseCompatibilityTest.bundledSdkVersionOpensFormAndReturnsOneSubmittedResult`. The test checked the installed package `versionName` and `versionCode`, zero initial results, the SDK version in Integration controls, and one `Submitted` result with one attempt and one callback after Close. `verify-release.sh` supplied the expected versions as instrumentation arguments and required an exact `OK (1 test)` result for each run.

| Host | `versionCode` | SDK | Result | Instrumentation time |
| --- | ---: | --- | --- | ---: |
| 1.0.0 | 1 | 1.0.0 | PASS — `OK (1 test)` | 3.8 s |
| 1.0.0 | 1 | 1.1.0 | PASS — `OK (1 test)` | 3.7 s |
| 1.1.0 | 2 | 1.0.0 | PASS — `OK (1 test)` | 3.8 s |
| 1.1.0 | 2 | 1.1.0 | PASS — `OK (1 test)` | 3.5 s |

The Host `1.0.0` + SDK `1.1.0` pair exercises old Host integration code that only uses APIs present in the frozen `1.0.0` baseline against the newer SDK.

The compatibility test also resolves expected Host and SDK versions from Host `BuildConfig` fields when instrumentation arguments are absent. The standard Host instrumentation task `./gradlew --offline :host-app:connectedDebugAndroidTest` completed on API 37 with `18` tests, `0` failures, `17` passed, and `1` expected API-gated skip. This run included `ReleaseCompatibilityTest` without any extra arguments.

## Update and rollback — API 37

The same runner kept the app package in place across installs and verified package and SDK versions after each replacement. Each step began from the previous installed package without clearing app data.

| Step | Install action | Verified state | Result |
| --- | --- | --- | --- |
| Baseline install | Fresh `adb install` of Host 1.0.0 / SDK 1.0.0 | Host 1.0.0, code 1, SDK 1.0.0, clean state, flow passes | PASS — 3.5 s |
| Update | `adb install -r` of Host 1.1.0 / SDK 1.1.0 | Host 1.1.0, code 2, SDK 1.1.0, clean state, flow passes | PASS — 3.4 s |
| SDK rollback | `adb install -r` of Host 1.1.0 / SDK 1.0.0 at the same code 2 | Host 1.1.0, code 2, SDK 1.0.0, flow passes | PASS — 3.6 s |
| SDK re-upgrade | `adb install -r` of Host 1.1.0 / SDK 1.1.0 | Host 1.1.0, code 2, SDK 1.1.0, flow passes | PASS — 3.6 s |
| Host and SDK rollback | `adb install -r -d` of Host 1.0.0 / SDK 1.0.0 | Host 1.0.0, code 1, SDK 1.0.0, flow passes | PASS — 3.7 s |

The update required no uninstall or downgrade flag because the Host `versionCode` increased from 1 to 2. The full rollback required `-d` because Android rejects installing a lower `versionCode` otherwise. Replacing the package started a clean app process, so the in-memory result count and controls returned to defaults; no persisted draft or settings migration is part of this demo.

## Regression and workspace checks

`bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0` also passed on the same AVD after the release pass. It built the default project-dependency Host and SDK artifacts and reported:

- **26 JVM tests PASS**: 22 SDK and 4 Host.
- **23 instrumentation tests PASS, 1 expected SKIP**: 7 SDK, 4 local Host, 7 HTTP Host passed (the API-gated fallback method was skipped), and 5 Stage 6 mobile integration tests. This describes the original Stage 7 run; later P1-01 regression evidence is in the [Stage 6 verification follow-up](stage-6-verification.md).
- **Android Lint**: zero errors; 11 warnings across SDK and Host. No new release-blocking lint error was reported.

## Limits

- Device execution in this pass was limited to API 37. API 23/35 behavior was not rerun for these Gradle and version changes.
- Update and rollback used debug-signed APKs and `adb`, not a store rollout, signing-key rotation, or staged rollout. Release APK signing and external distribution remain out of scope.
- The matrix resolves both SDK releases from local Maven. Publishing to a remote repository was not performed.
- The project has no persistent user data. Update and rollback checks confirm clean launch and compatible result handling; they do not claim data migration or state restoration.

## Reproduce

```sh
bash scripts/test-jvm-abi.sh
bash scripts/verify-release.sh --offline
bash scripts/verify-release.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
./gradlew --offline :host-app:connectedDebugAndroidTest
```

Use the serial and name of your dedicated AVD. To publish one SDK release directly:

```sh
./gradlew -p release-baselines/feedback-sdk-1.0.0 publishReleasePublicationToLocalRepository
./gradlew :feedback-sdk:publishReleasePublicationToLocalRepository
```

To build one Host pair against local Maven:

```sh
./gradlew :host-app:assembleDebug :host-app:assembleDebugAndroidTest \
  -PuseMavenSdk=true -PfeedbackSdkVersion=1.0.0 \
  -PhostVersionCode=1 -PhostVersionName=1.0.0
```
