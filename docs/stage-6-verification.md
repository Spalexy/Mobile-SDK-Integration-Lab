# Stage 6 verification

The [mobile integration contract](stage-6-requirements.md) defines MOB-01 through MOB-05. Use a dedicated synthetic AVD.

| Requirement | Automated evidence | Additional check |
| --- | --- | --- |
| MOB-01 | `MobileIntegrationPolicyTest.acceptsOnlyTheExactVersionedLink`, `MobileIntegrationTest.coldLinkOpensAndWarmDuplicateKeepsTheDraft` and `MobileIntegrationAccessTest.newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn`. | Resolve an external VIEW intent using the Android manifest. |
| MOB-02 | `MobileIntegrationTest.disablingRevokesOpenFormAndUnavailableUsesTheDefaultForBothEntries`, `MobileIntegrationAccessTest.newTaskLinkCannotBypassDisabledConfig` and `MobileIntegrationAccessTest.disablingPendingRequestInAnotherTaskRevokesSharedFormAndIgnoresCompletion`. | Disable while a form is active, verify no terminal result, then try both entries with the unavailable default. |
| MOB-03 | `MobileIntegrationTest.switchDuringPendingAndLogoutClearTheSessionAndIgnoreDelayedWork`, `FeedbackRevocationTest.revocationCancelsPendingTransportAndRejectsStaleCompletion`, `MobileIntegrationAccessTest.newTaskLinkCannotBypassLogout`, `newTaskLinkCannotBypassLogoutAndDisabledTogether` and `logoutInAnotherTaskRevokesPendingRequestAndClearsSharedSession`. | Check that late completion has no visible effect after switching synthetic users. |
| MOB-04 | `MobileIntegrationTest.rotationAndBackgroundRetainDraftAndDoNotRestartPending`, `MobileIntegrationAccessTest.newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn`, `integrationControlsStayWithTheirTaskAndShareTheActiveForm` and `restoringSessionAndConfigAllowsNewTaskLinkAgain`. | Kill the background process and return to its task to check the empty restoration path. |
| MOB-05 | `MobileIntegrationTest.analyticsIsOrderedAndFailureDoesNotAffectSubmission` and `MobileIntegrationPolicyTest.failedAnalyticsDeliveryDoesNotReplayAndLedgerIsBounded`. | Compare actual event sequence to the contract and verify no draft or retry of failed analytics delivery. |

## Executed

On the dedicated API 37 AVD, `bash scripts/verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0` passed 26 JVM and 32 instrumentation checks. Instrumentation included seven SDK, four local Host, eight HTTP Host, five Stage 6 and eight multi-task access checks. The SDK AAR, both Host APKs and both test APKs built. Lint reported zero errors and 11 warnings, including three string-format heuristics for analytics attempt labels.

The P1-01 regression run first compiled `MobileIntegrationAccessTest` against baseline `0311156` in a detached worktree and executed it on the same API 37 AVD. All eight tests failed on their first cross-task expectation with `ComposeTimeoutException`, including the logout, disabled and combined bypass cases, shared form/draft, access revocation and restore cases. After the fix, all eight passed in 45.1 s. The tests launch linked tasks with explicit `NEW_TASK | MULTIPLE_TASK` through `am start`, because `ActivityScenario.launch` rewrites its Intent with `NEW_TASK | CLEAR_TASK` and removes the original task.

`HostApplication` now owns one process-wide `MobileIntegration`; every `MainActivity` attaches on create and detaches on destroy. Destroying the last Activity without a configuration change revokes any live form, closes HTTP and resets in-memory defaults, while rotation and task switching retain the shared owner. `HostUiState`, an Activity-scoped ViewModel, keeps Integration controls visibility per task. Entry notices follow signed-out, then disabled, then already-open precedence.

The standard `:host-app:connectedDebugAndroidTest` task ran all 26 Host instrumentation tests in one process on API 37: 25 passed, one API-gated skip and zero failures.

The first Stage 6 run stopped in local Host tests because the Activity replaced its launch Intent and AndroidX ActivityScenario could no longer match it. The corrected Activity leaves the Intent intact and uses saved instance state to suppress routing during restoration.

The separate process-death smoke resolved an external VIEW intent to the installed Host, entered a draft, sent the app to the background, and verified that `am kill` removed the old PID while the task still existed. Launching the existing task gave a different PID on the same task ID. The restored UI had no open form or draft, zero results, and zero analytics events.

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
