# Stage 8 — CI and quality gates

The [Android workflow](../.github/workflows/quality.yml) runs the same `scripts/ci.sh` profiles as local development. The workflow uses the repository wrapper, JDK 17, SDK Platform 35 and a disposable Ubuntu runner. The emulator lane installs the Google APIs x86_64 image for API 35 and explicitly selects one AVD.

| ID | Completion criterion | Gate and evidence |
| --- | --- | --- |
| CI-01 | Every PR and main push runs the fast quality gate. | `checks` builds SDK and Host, runs offline-parser regression tests and JVM tests, and checks Lint. `quality.json` reports JVM counts and Lint errors/warnings per module. Missing reports, zero tests, unexpected JVM skips and errors fail the gate. |
| CI-02 | Main pushes and manual runs on main check the Android integration. | `device` runs the strict instrumentation plan on API 35. On that API, the existing API 23 fallback is an expected SKIP. Missing tests, unexpected skips, false success and instrument crashes fail the lane. |
| CI-03 | The release lane verifies reproducible release candidates and rollback. | `release` checks the frozen manifest hashes, AAR/POM metadata, ABI and legacy JVM consumer, builds four Host/SDK pairs, then runs nine compatibility/update/rollback checks if an AVD is selected. The current AAR and matching demo APK are staged together only after the gate succeeds, with `SHA256SUMS`. |
| CI-04 | Preserve actionable, scoped evidence. | Each started profile writes its status, revision and worktree state. Hosted retention is seven days. Artifact input is confined to this evidence tree. It contains no raw runner output, XML with local metadata, Gradle cache, settings, signing material or secrets. |
| CI-05 | Keep delivery separate from publication. | The workflow creates temporary artifacts with read-only repository permissions and credential persistence disabled. Remote Maven, releases, store deployment, and repository rules are outside this stage. |

## Local commands

```sh
bash scripts/ci.sh checks --offline
bash scripts/ci.sh release --offline
bash scripts/ci.sh device --offline --emulator emulator-5554 Medium_Phone_API_35
bash scripts/ci.sh release --offline --emulator emulator-5554 Medium_Phone_API_35
```

Omit `--offline` when Gradle must fetch dependencies. Use only an explicitly selected test AVD. The release command installs and removes the demo app on that AVD as part of compatibility checks. Use a disposable AVD or accept losing its demo app state.

Evidence is in `build/ci-evidence/<profile>/`. `result.txt` reports the profile’s PASS or FAIL and the last phase. `device-status.txt` reports a deliberate local SKIP when device checks were out of scope. PRs run the fast job only. A failed or cancelled run cannot qualify as a release candidate. The hosted device job is pending its first run after a separately approved publication. No branch protection or required check settings were changed.

## Local verification

The offline profiles passed on JDK 17. The quality run passed 29 JVM tests and 24 offline instrumentation gate tests. Lint reported zero errors and 11 warnings. The release run passed the ABI fixtures and legacy JVM check, built all four Host/SDK combinations, and verified both candidate artifact hashes. The local release profile recorded the device gate as SKIP.

Synthetic evidence checks accepted a clean JVM/Lint report and omitted private XML fields. They rejected a missing module report, JVM failure or unexpected skip, and fatal Lint. An independent review identified that a release assumption skip could be counted as a pass. The release lane now validates raw AndroidJUnitRunner events using the same parser as the main device gate. Its regression fixture rejected a skip, a different test ID, and a truncated run despite a positive JUnit summary.

An emulator was already active locally, so this change did not rerun either device profile or exercise the hosted AVD setup. Historical API 23/35/37 runs describe the existing test suites. The hosted workflow still needs its first run on main.

## Runner toolchain provisioning follow-up

Both jobs set up Temurin 17 with the full commit SHA for actions/setup-java v4.2.2. They install Android command-line tools through android-actions/setup-android v3.2.2 pinned to its full release commit, then request only the platform, Build Tools and platform-tools required by the fast job. The release job also requests emulator and the API 35 Google APIs x86_64 image. Each job fails early if the action did not export ANDROID_HOME or sdkmanager is missing. The release job retains its KVM and boot gates.

Provenance: [setup-java v4.2.2](https://github.com/actions/setup-java/releases/tag/v4.2.2), [setup-android v3.2.2](https://github.com/android-actions/setup-android/releases/tag/v3.2.2), [setup-android pinned commit](https://github.com/android-actions/setup-android/commit/9fc6c4e9069bf8d3d10b2204b1fb8f6ef7065407). The workflow has not yet been run on a hosted runner with this provisioning change.
