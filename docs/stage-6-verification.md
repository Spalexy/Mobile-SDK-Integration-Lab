# Stage 6 verification

The [mobile integration contract](stage-6-requirements.md) defines MOB-01 through MOB-05. Use a dedicated synthetic AVD.

| Requirement | Automated evidence | Additional check |
| --- | --- | --- |
| MOB-01 | `MobileIntegrationPolicyTest.acceptsOnlyTheExactVersionedLink`, `MobileIntegrationTest.coldLinkOpensAndWarmDuplicateKeepsTheDraft` and `MobileIntegrationAccessTest.newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn`. | Resolve an external VIEW intent using the Android manifest. |
| MOB-02 | `MobileIntegrationTest.disablingRevokesOpenFormAndUnavailableUsesTheDefaultForBothEntries`, `MobileIntegrationAccessTest.newTaskLinkCannotBypassDisabledConfig`, `MobileIntegrationAccessTest.disablingPendingRequestInAnotherTaskRevokesSharedFormAndIgnoresCompletion` and `lastActivityDestroyedInSameProcessLinkCannotBypassDisabledConfig`. | Disable while a form is active, verify no terminal result, then try both entries with the unavailable default. |
| MOB-03 | `MobileIntegrationTest.switchDuringPendingAndLogoutClearTheSessionAndIgnoreDelayedWork`, `FeedbackRevocationTest.revocationCancelsPendingTransportAndRejectsStaleCompletion`, `MobileIntegrationAccessTest.newTaskLinkCannotBypassLogout`, `newTaskLinkCannotBypassLogoutAndDisabledTogether`, `logoutInAnotherTaskRevokesPendingRequestAndClearsSharedSession`, `lastActivityDestroyedInSameProcessLinkCannotBypassLogout` and `lastActivityDestroyedInSameProcessLinkCannotBypassBothGates`. | Check that late completion has no visible effect after switching synthetic users. |
| MOB-04 | `MobileIntegrationTest.rotationAndBackgroundRetainDraftAndDoNotRestartPending`, `MobileIntegrationAccessTest.newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn`, `integrationControlsStayWithTheirTaskAndShareTheActiveForm`, `restoringSessionAndConfigAllowsNewTaskLinkAgain` and the three `lastActivityDestroyedInSameProcessLinkCannotBypass…` tests. | Kill the background process and return to its task to check the empty restoration path. |
| MOB-05 | `MobileIntegrationTest.analyticsIsOrderedAndFailureDoesNotAffectSubmission` and `MobileIntegrationPolicyTest.failedAnalyticsDeliveryDoesNotReplayAndLedgerIsBounded`. | Compare actual event sequence to the contract and verify no draft or retry of failed analytics delivery. |

## Executed

The initial P1-01 follow-up on the dedicated API 37 AVD ran `bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0`: 26 JVM tests passed and instrumentation reported 31 PASS, 1 expected SKIP (seven SDK, four local Host, seven HTTP Host passed and one API-gated fallback skipped, five Stage 6 and eight multi-task access checks). The SDK AAR, both Host APKs and both test APKs built. Lint reported zero errors and 11 warnings, including three string-format heuristics for analytics attempt labels.

The P1-01 regression run first compiled `MobileIntegrationAccessTest` against baseline `0311156` in a detached worktree and executed it on the same API 37 AVD. All eight tests failed on their first cross-task expectation with `ComposeTimeoutException`, including the logout, disabled and combined bypass cases, shared form/draft, access revocation and restore cases. After the fix, all eight passed in 45.1 s. The tests launch linked tasks with explicit `NEW_TASK | MULTIPLE_TASK` through `am start`, because `ActivityScenario.launch` rewrites its Intent with `NEW_TASK | CLEAR_TASK` and removes the original task.

`HostApplication` now owns one process-wide `MobileIntegration`; every `MainActivity` attaches on create and detaches on destroy. Destroying the last Activity without a configuration change revokes any live form, closes HTTP and resets transient UI/transport state while retaining session and config until process death. Rotation and task switching retain the shared owner. `HostUiState`, an Activity-scoped ViewModel, keeps Integration controls visibility per task. Entry notices follow signed-out, then disabled, then already-open precedence.

The initial P1-01 follow-up standard `:host-app:connectedDebugAndroidTest` task ran all 26 Host instrumentation tests in one process on API 37: 25 passed, one API-gated skip and zero failures. This includes the additional release compatibility test not run by `verify.sh`.

An independent review of the initial fix reproduced a remaining access bypass on API 37 without process death: a Host launched with `NO_HISTORY | NEW_TASK | CLEAR_TASK` had feedback disabled and signed out; Home destroyed its last Activity; a new VIEW task opened a form at the unchanged PID. The follow-up retains the original in-process access policy even with no Host Activities. Three new Android tests separately exercise logout, disable, and both, assert the absence of live Host Activities before reopening, assert the original process/application identity, and verify explicit policy restoration before successful entry. Access-changing test classes explicitly restore synthetic access through the regular policy methods at test teardown; the application no longer relies on Activity destruction to reset access for test isolation.

The subsequent corrected API 37 run of `verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0` completed successfully: **26 JVM PASS, 34 instrumentation PASS, 1 expected API-gated SKIP, 0 FAIL** (7 SDK, 4 local Host, 7 HTTP Host and 1 fallback skip, 5 Stage 6, 11 multi-task access). The 11 access tests, including all three no-live-Activity tests, passed in 43.439 s. Both Host builds and the SDK/test artifacts assembled; Lint reported 0 errors and 11 warnings. The original process-death smoke was not rerun in this follow-up. The subsequent standard `:host-app:connectedDebugAndroidTest` run also succeeded on the same API 37 AVD; the final Gradle test XML contained 29 unique testcase entries, 28 PASS, 1 expected SKIP, 0 failures and 0 errors, including all 11 access tests and the release compatibility test. Counts use the XML, not the live Gradle console progress counter.

The first Stage 6 run stopped in local Host tests because the Activity replaced its launch Intent and AndroidX ActivityScenario could no longer match it. The corrected Activity leaves the Intent intact and uses saved instance state to suppress routing during restoration.

The earlier separate process-death smoke resolved an external VIEW intent to the installed Host, entered a draft, sent the app to the background, and verified that `am kill` removed the old PID while the task still existed. Launching the existing task gave a different PID on the same task ID. The restored UI had no open form or draft, zero results, and zero analytics events.

Device coverage in this pass is limited to API 37 and the process-death smoke began in Editing. Same-process Pending and screen rotation were exercised separately. Revocation of an in-flight HTTP call was checked at the SDK cancellation boundary. The user switch device test used the local simulator.

## Reproduce

```sh
bash scripts/verify.sh --offline
bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0
```

Substitute the serial and name of the dedicated AVD. Deliver the custom link from outside the app with:

```sh
adb -s SDK_TEST_SERIAL shell am start -W -a android.intent.action.VIEW \
  -d 'mobilesdklab://feedback/open?version=1' -p dev.mobilesdklab.host
```

For process recreation, start from that link and enter a synthetic draft. Press Home, run `adb -s SDK_TEST_SERIAL shell am kill dev.mobilesdklab.host`, and confirm the package PID disappears. Return to the existing task from Recents and confirm a new PID, no open form or restored draft, zero results and an empty analytics journal. Then open a new form. Activity recreation alone exercises a different boundary and does not count as process death.
