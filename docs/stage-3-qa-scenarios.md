# Stage 3 · Risk-based QA scenarios and traceability

**Baseline:** `e490b66` ([published commit](https://github.com/Spalexy/Mobile-SDK-Integration-Lab/commit/e490b662e8bd563aa5d4fc1c09837c38784b1e96)). **Deliverable:** QA scenario design and evidence mapping, not a new execution run. The Stage 1 [requirements](requirements.md), Stage 2 [acceptance criteria](stage-2-requirements.md), and [integration contract](integration-contract.md) define the expected behavior. Stage 1 and Stage 2 verification reports record historical acceptance; a test name in this catalog is not evidence of a new pass.

## Test approach and environment

- **P0:** wrong/duplicate terminal results, blocked dismissal, stale attempts, unintentional transmission, privacy leak. These threaten the host integration contract. **P1:** input boundaries, accessibility, settings/counters, observability, compatibility. **P2:** lower-risk additional UX combinations.
- Exercise the actual Host App for the integration boundary, SDK Compose tests for interaction and semantics, JVM tests for deterministic transitions, callbacks and diagnostics, static/build checks for dependency and permission boundaries. Do not use mock-only verification as proof of real-host behavior.
- Use JDK 17, Gradle wrapper 8.9, Android SDK Platform 35, isolated API 23/35/37 AVDs; synthetic feedback only. Run instrumentation with the correct dedicated emulator serial and existing APK variants as documented in [Stage 2 verification](stage-2-verification.md). Never target a personal device or its clipboard. Restore network state after offline checks.
- Common precondition: fresh Host App launch, no previous result, default Always succeed / 1 s, unless a scenario says otherwise. For SDK/model checks use a new SDK instance with an in-memory result observer and deterministic simulator. Each check verifies actual accepted attempts and host callbacks separately. Use state-based waits (12 s integration timeout) and capture event sequence, counts and actual/expected values on failure; never log draft contents.
- Evidence legend: **H** = historical verification reported in Stage 1/2, **J** = JVM, **D** = device Compose or scheduler, **I** = real Host App integration, **S** = source/build/manual inspection. **Planned** = additional check not executed; do not count it as a pass. A row may have partial automation with other assertions supported by historical walkthroughs.

## Scenario catalog

| ID / priority | Requirement(s) | Level and preconditions | Actions | Expected result | Evidence |
| --- | --- | --- | --- | --- | --- |
| TC-01 / P0 | HOST-01, HOST-02 | Host; fresh launch | Tap Open feedback twice rapidly; close; attempt second close at SDK boundary; reopen | One form only, initially no outcome; Close emits one Cancelled; no duplicate callback; fresh form opens, host count stays accurate | H, J: A01; S: Stage 1 walkthrough / HOST-01 |
| TC-02 / P1 | SDK-01, SDK-05 | SDK UI / Host; new form, no rating | Enter synthetic comment without rating; try Submit; Back (dismiss IME first if needed) | Blank before input; Submit disabled without rating; zero accepted attempts; exactly one Cancelled on actual form dismissal | H, D: A18; I: A24 |
| TC-03 / P1 | SDK-01, SDK-02, SDK-03 | SDK UI / Host; success preset, no comment initially | Select 1 then 5; Submit; wait for success; Close. Run with synthetic draft separately | Only 5 selected; empty comment valid; one attempt with final inputs; progress then success; one Submitted on Close | H, D: A17; J: A02; S: historical Stage 1 walkthrough for empty comment |
| TC-04 / P0 | SDK-02, PG-03 | Host with Always succeed at 5 s. SDK form with a synthetic draft. SDK scheduler with Fail once, then succeed at each delay | In the Host and form checks, submit, try Submit/Close/Back and input edits during Pending, then close after success. For timing, measure uptime from acceptance to the simulator callback on Submit and Retry | Pending blocks edits, extra attempts and dismissal. Host shows one attempt, then one Submitted callback and count +1 on Close. The scheduler delivers once on the main looper for each attempt at or after 250/1000/5000 ms, with failure followed by success | H, J: A02/A11; D: A17/A27 (A27 timing); I: A21 (Host flow) |
| TC-05 / P0 | SDK-03, HOST-02, PG-02, PG-03 | Host; Always succeed | Submit, wait for success, try Submit, close using Close or actual form Back; repeat close at model boundary | No more submissions; no callback before close; Submitted once; running host result count +1 | H, J: A02; I: A21; S: Stage 1 success walkthrough |
| TC-06 / P0 | SDK-04, PG-02, PG-03 | Host; Fail once, then succeed, 250 ms; enter synthetic draft A | Submit; wait for failure; edit rating and comment to B; Retry; wait for success; Close | Failure retains editable draft; second attempt uses accepted updated rating/comment; 2 attempts and no callback until one Submitted on Close | H, J: A03/A09; D: A19; I: A23 |
| TC-07 / P0 | SDK-04, HOST-02, PG-02 | Host; Always fail, 250 ms | Submit, wait for error, Retry, wait for error; Close. Separate Stage 1 Back after failure | Both attempts fail, draft editable; 2 accepted attempts and 0 callbacks before close; one Failed on Close/Back | H, J: A04/A14; I: A22; S: Stage 1 Back/gesture/Close walkthrough |
| TC-08 / P0 | SDK-05, HOST-02, PG-02 | Host; open form with no accepted attempt | Close or Back from Editing; with keyboard repeat Back until form receives event | No attempt, exactly one Cancelled; host count +1, no success or failure result | H, J: A01; D: A18; I: A24 |
| TC-09 / P1 | SDK-06 | SDK UI and JVM; select rating, edit synthetic comment | Enter 999 ASCII graphemes, paste one composite emoji, try append another letter; Submit | Count 999 then 1000; composite emoji intact; overflow rejected preserving accepted draft; exact accepted snapshot at Submit | H, J: A05/A06; D: A20 |
| TC-10 / P1 | SDK-06, SDK-04 | SDK UI and JVM; failure, editable empty draft | Paste 1001 combining-letter clusters, observe rejection; paste 1000 clusters, Retry | First paste rejected whole (working assumption), limit visible; 1000 accepted; Retry snapshot equals accepted text | H, J: A07; D: A16 |
| TC-11 / P0 | SDK-02, SDK-04, HOST-02, PG-03 | SDK model, controlled attempts | Submit; duplicate submit; fail attempt 1; start retry; inject stale success from attempt 1; complete current retry; duplicate completion; close twice; reopen and inject old attempt | Only current attempt can change Pending; ignored events cause no extra accepted attempt, result, or new-interaction mutation; one terminal result per closed interaction | H, J: A02/A03/A04/A11/A13 |
| TC-12 / P1 | PG-01 | Host; fresh launch | Observe default success/1 s; choose 5 s, open form; check scenario controls unavailable; run 250 ms variant and change setup only after return | Defaults correct; selected settings held through open and retry; no mid-run control; next run captures new selection | H, I: A21/A22/A23; J: A14 (configured delays) |
| TC-13 / P0 | PG-02, HOST-02, PG-05 | Host; Fail once, then succeed, 250 ms | Complete two successive runs, with one failure and one success each, without restarting | Each interaction starts blank and attempts/callbacks reset; host count 1 then 2; fail-once resets; one Submitted per run | H, J: A09/A10; I: A23 |
| TC-14 / P1 | PG-04, PG-03 | Host; success and always-fail variants; model observer | Inspect live summary while pending; expand timeline after exit; for failed retry verify both completions | Ordered open/edit/pending/start/complete/state/close/host-result, monotonic sequence; no callback entry before host receives it; ignored taps do not increment | H, J: A13; I: A21/A22/A24 |
| TC-15 / P1 | PG-05 | Host; Fail once, then succeed, 250 ms; fresh launch | Execute exactly two successive fail-once-then-succeed interactions as defined in TC-13: each starts blank, fails once, succeeds on Retry, and closes with one Submitted, so host counts are 1 then 2. After the second close, expand the timeline, tap Clear diagnostics, then open a new form | At the second result host count is 2 and latest outcome is Submitted; each open resets attempts/callbacks, displayed outcome, timeline, rating selection, and draft while keeping preset and delay. Clear leaves attempts 0 and callbacks 0, removes Show/Hide timeline, Clear, old events, and interaction state, and keeps count 2, outcome, preset, and delay. The next open has no selected rating, disabled Submit, a blank draft, and exactly two timeline entries, Opened then Editing, with no old events | H, I: A23; J: A25 (fresh summary) |
| TC-16 / P1 | PG-06 | JVM diagnostics, synthetic events | Record Opened, 30 start/complete pairs then host Failed | Exactly latest 50 entries, sequence 13–62, dropped 12, attempts 30/callbacks 1; new collector empty | H, J: A25 |
| TC-17 / P0 | QA-02, PG-06, HOST-02 | Host + SDK source/boundaries; synthetic marker only | Submit and retry marker; inspect result type, rendered timeline, sampled app logs/private storage; close | Host receives only enum; marker absent from diagnostics/sampled logs and private files; draft cleared on close; only typed metadata emitted, no free-form user data; test clipboard in memory | H, J: A02/A13; I: A23; S: Stage 1 QA-02 and Stage 2 privacy/clipboard audit |
| TC-18 / P0 | QA-01, PG-01, PG-06 | Dedicated AVD offline: airplane mode on, Wi-Fi off, no active default network; run both legacy presets and Playground suite | Verify scheduler 1 s/main looper; perform success, always fail, retry success and cancel; inspect app permission manifest; restore original connectivity | Local completion works at selected delays, no network dependency, expected counters/outcomes; no Internet permission; original settings restored | H, J: A08/A09/A10/A14; D: A15; I: A21–A24; S: Stage 1 QA-01, Stage 2 PG-06 offline report |
| TC-19 / P1 | QA-03 | Device UI; editing, pending, failed, succeeded states | Inspect rating semantics including selected state, named actions and visible status; enter multiline input and scroll to actions with IME | Accessible labels and selected value, status visible, actions reachable; Back follows form contract when delivered | H, D: A17–A20/A16; S: Stage 1 QA-03 and layout/IME walkthrough |
| TC-20 / P1 | QA-04 | SDK-only build and static dependency inspection | Assemble SDK without host build; inspect module dependencies and packaged manifests | No host class/resource coupling; SDK AAR no launcher/test activity; Host App independently integrates SDK; test Activity instrumentation only | H, S: Stage 1 QA-04 / Stage 2 regression notes |
| TC-21 / P0 | PG-03, PG-04, HOST-02 | SDK model with separate observer exception and reentrancy checks | Throw on each notification during submit/fail/retry/succeed/close. In the reentrancy check, call open from diagnostics and then from onResult. Send repeated Close and stale completion after reopening | Observer exceptions do not interrupt the flow. Diagnostic opens return null through FormClosed. onResult opens a fresh form synchronously, and old events do not affect its pending attempt or result | H, J: A12 (observer exceptions), A26 (reentrancy) |
| TC-22 / P1 | PG-07, QA-03, SDK-06 | Dedicated fresh AVDs API 23, 35, 37 | Install test build variants; run SDK and Host instrumentation suites using state waits; compare results | 6 SDK + 4 actual host tests per supported API as recorded; paste uses in-memory clipboard; no personal device data changed | H, D: A15–A20; I: A21–A24; S: Stage 1 follow-up / Stage 2 notes |

### Additional manual checks (planned, not executed in Stage 3)

| ID / priority | Requirement | Actions and oracle | Why still valuable |
| --- | --- | --- | --- |
| TC-23 / P1 | SDK-01, QA-03 | On a fresh form tap each rating 1..5 in turn; inspect selected semantics and enabled Submit; only the current value is selected. | Explicit exhaustive rating coverage is not asserted by the named test suite. |
| TC-24 / P1 | PG-01, PG-02, PG-03 | Run all 3 preset × 3 delay combinations in the real Host App on a dedicated AVD. Compare selected settings, accepted attempts, callbacks, and terminal outcomes. | The historical Host suite samples these settings. A27 checks delay lower bounds at the SDK callback boundary. The full Host matrix remains planned. |
| TC-25 / P1 | PG-05 | Complete a synthetic run, select nondefault setup, terminate the demo process while no form is open, relaunch. Observe default success/1 s, empty timeline and zero host result count. | End-to-end restart reset deserves its own explicit record; process recreation during active interaction is FUT-05, not part of this check. |
| TC-26 / P1 | PG-06, PG-04 | On Always fail, retry repeatedly until >50 events; compare UI dropped count, visible chronological 50 entries and exact attempt/callback counts before and after Close. | JVM eviction is verified; direct Host UI overflow rendering is not named in the historical tests. |
| TC-27 / P2 | SDK-06, QA-03 | Repeat grapheme-boundary and long multiline editing using different keyboards on an isolated small-screen AVD; verify rejection, scroll and visible controls. | Extra device/keyboard variability, not a claim of additional historical execution. |

## Evidence index (existing automated tests)

A01–A25 identify baseline methods. A26 and A27 are follow-up tests, and the current A21 checks the Host flow without measuring UI elapsed time. Historical execution and its limits are in [Stage 1 verification](stage-1-verification.md) and [Stage 2 verification](stage-2-verification.md).

| Alias | Source test and method | Level |
| --- | --- | --- |
| A01 | `FeedbackSdkTest.repeatedOpenAndCloseDeliverOneCancellationAndAllowFreshOpen` | J |
| A02 | `FeedbackSdkTest.pendingBlocksEditsSubmissionAndCloseUntilSuccess` | J |
| A03 | `FeedbackSdkTest.retryUsesCurrentInputAndIgnoresEarlierAttemptCompletion` | J |
| A04 | `FeedbackSdkTest.failedCloseReportsOnceAndOldAttemptCannotCompleteNewInteraction` | J |
| A05 | `CommentLengthTest.countsCombinedCharactersAndEmojiAsSingleClusters` | J |
| A06 | `CommentLengthTest.acceptsBoundaryAndRejectsOverflowWithoutChangingDraft` | J |
| A07 | `CommentLengthTest.rejectsOversizedPasteAfterFailureAndRetriesWithAcceptedText` | J |
| A08 | `LocalFeedbackSimulatorTest.successReturnsTheSameAttemptAfterOneSecond` | J |
| A09 | `LocalFeedbackSimulatorTest.failOnceThenSucceedUsesTheUpdatedAttemptOnRetry` | J |
| A10 | `LocalFeedbackSimulatorTest.reopeningWithTheSameProfileStartsWithAFailureAgain` | J |
| A11 | `LocalFeedbackSimulatorTest.interactionRejectsDuplicateSubmissionAndStaleCompletion` | J |
| A12 | `FeedbackDiagnosticsTest.observerExceptionsAtEveryBoundaryStillAllowRetryCloseAndReopen` | J |
| A13 | `FeedbackDiagnosticsTest.diagnosticsTrackAcceptedAttemptsAndIgnoreStaleCompletion` | J |
| A14 | `FeedbackDiagnosticsTest.simulatorUsesConfiguredDelayAndAlwaysFailsEachRetry` | J |
| A15 | `LocalFeedbackSchedulerTest.defaultSchedulerDeliversOneResultOnMainLooperAfterDelay` | D |
| A16 | `FeedbackFormUiTest.oversizedPasteIsRejectedAndRetryUsesAcceptedPaste` | D |
| A17 | `FeedbackFormUiTest.changedRatingSubmitsOnceAndBackKeepsPendingFormOpen` | D |
| A18 | `FeedbackFormUiTest.commentWithoutRatingCannotSubmitAndBackCancelsWithoutAttempt` | D |
| A19 | `FeedbackFormUiTest.retryUsesEditedCommentAndDeliversOnlySuccessOnClose` | D |
| A20 | `FeedbackFormUiTest.compositeEmojiFitsAtLimitAndNextEditIsRejected` | D |
| A21 | `PlaygroundTest.delayedSuccessBlocksDuplicateSubmitAndBackUntilOneResultOnClose` | I |
| A22 | `PlaygroundTest.alwaysFailFailsBothAttemptsThenReportsFailureOnce` | I |
| A23 | `PlaygroundTest.failOnceReplayResetsScenarioAndClearKeepsOutcomeAndHostCount` | I |
| A24 | `PlaygroundTest.backBeforeSubmitReportsCancellationWithoutAttempt` | I |
| A25 | `PlaygroundDiagnosticsTest.timelineDropsOldestEntriesWithoutResettingCountersOrSequence` | J |
| A26 | `FeedbackSdkTest.diagnosticObserverCannotReopenUntilResultCallbackReleasesSlot` | J |
| A27 | `LocalFeedbackSchedulerTest.configuredDelaysApplyToInitialAttemptAndRetryOnMainLooper` | D |

## Requirement traceability matrix

The historical PASS column means the stage report recorded acceptance for that requirement. It does not imply every new planned scenario has been run. An S reference includes historical manual or source/build observations, not automated test execution.

| Requirement | Catalog scenarios | Historical acceptance | Additional planned checks |
| --- | --- | --- | --- |
| HOST-01 | TC-01 | Stage 1 PASS; A01, host walkthrough | — |
| HOST-02 | TC-01, TC-05, TC-07, TC-08, TC-11, TC-13, TC-17, TC-21 | Stage 1 PASS; SDK model + I | — |
| SDK-01 | TC-02, TC-03 | Stage 1 PASS; A17/A18, host walkthrough | TC-23 |
| SDK-02 | TC-03, TC-04, TC-11 | Stage 1 PASS; A02/A11/A17/A21 | — |
| SDK-03 | TC-03, TC-05 | Stage 1 PASS; A02/A17/A21 | — |
| SDK-04 | TC-06, TC-07, TC-10, TC-11 | Stage 1 PASS; A03/A04/A09/A16/A19/A22/A23 | — |
| SDK-05 | TC-02, TC-08 | Stage 1 PASS; A01/A18/A24 | — |
| SDK-06 | TC-09, TC-10, TC-22 | Stage 1 PASS; A05–A07/A16/A20 | TC-27 |
| QA-01 | TC-18 | Stage 1 PASS; A08/A15, offline walkthrough | — |
| QA-02 | TC-17 | Stage 1 PASS; source, synthetic marker sampling, A02 | — |
| QA-03 | TC-19, TC-22 | Stage 1 PASS; UI semantics and layout walkthrough | TC-23, TC-27 |
| QA-04 | TC-20 | Stage 1 PASS; SDK-only build and dependency/manifest inspection | — |
| PG-01 | TC-12, TC-18 | Stage 2 PASS; A14/A21–A23 | TC-24 |
| PG-02 | TC-05–TC-08, TC-13 | Stage 2 PASS; A03/A04/A09/A10/A14/A21–A24 | TC-24 |
| PG-03 | TC-04–TC-06, TC-11, TC-14, TC-21 | Stage 2 PASS; A02–A04/A11–A13/A21 | TC-24 |
| PG-04 | TC-14, TC-21 | Stage 2 PASS; A12/A13/A21/A22/A24 | TC-26 |
| PG-05 | TC-13, TC-15 | Stage 2 PASS; A10/A23/A25 | TC-25 |
| PG-06 | TC-16–TC-18 | Stage 2 PASS; A13/A23/A25, offline/privacy checks | TC-26 |
| PG-07 | TC-22 | Stage 2 PASS; A21–A25 and SDK/JVM suites | — |

## Recorded evidence and release gate

- Stage 1 report: 12/12 historical acceptance; Stage 2 report: 7/7 historical acceptance. **19/19 requirements mapped**, not 19 new tests executed.
- Historical baseline reports: 15 JVM tests; 6 SDK and 4 Host App instrumentation tests passed on API 37 and on API 23/35 in follow-up. The updated SDK tests were re-run on API 37; Stage 2 Host App suite on API 37 was previously reported passing. Four Host App instrumentation tests passed on dedicated API 37 with airplane mode on and Wi-Fi off. The reports record lint without errors and independent SDK build. Clipboard isolation was implemented with an in-memory test manager in `e490b66`.
- Stage 3 follow-up on the local changes over `e490b66`. One cached offline build passed all 16 JVM tests (including A26), Android lint (0 errors, 5 warnings), and assembly of the Host debug APK and both instrumentation APKs.
- Targeted API 37 follow-up on `Medium_Phone_API_37.0`. A21 passed (1 Host test). A15 and A27 passed (2 SDK tests) after retrying the SDK runner, whose process exceeded the startup timeout on the first launch. A27 checked six attempts across the three delay presets, including one retry per preset. The remaining instrumented methods, other API levels, and offline device checks were not rerun.
- **27 automated methods referenced** by exact class and method; 22 evidence-backed design rows and 5 additional planned scenarios. Some evidence-backed rows combine automated and documented manual/source assertions; these are not 22 independently executed scenarios.
- Candidate release gate: all P0 must be satisfied on the agreed baseline and confirmed after behavior changes; review any failed/blocked P1 and document risk acceptance. Re-run SDK and real-host checks after implementation changes on affected API levels, with offline/privacy/compatibility checks selected based on risk. Planned additional checks above are NOT RUN; do not silently upgrade them to PASS. Record build SHA, API, test name, observation, result and failure evidence in a new execution report.
- **Out of scope / not tested:** FUT-01 real API acknowledgement/idempotency; FUT-02 remote flags and deep links; FUT-03 external analytics; FUT-04 login/session/draft isolation; FUT-05 active-interaction lifecycle recreation; FUT-06 independently versioned host/AAR compatibility. A local simulator and three Android API levels do not establish those claims.


## Compact viewport follow-up (QA-03 / PG-04 / TC-19 / TC-27)

The Host layout was verified on the dedicated API 37 AVD with synthetic data. At the prior implementation (`ba71301`), using a screen-size override of 840×1800 px, physical density 420 dpi, landscape, font scale 2.0, an active form, expanded diagnostic timeline and a repeated valid deep link, the UI showed only diagnostic counters/state/timeline and the duplicate-entry notice. Neither the form nor Integration controls was displayed after a vertical swipe outside the timeline. This confirmed the viewport issue rather than just a layout hypothesis.

The Host now constrains its diagnostics/notice/controls to an independently scrollable region (a side pane at widths of at least 600 dp, a bounded upper region in narrower windows) and gives the SDK form its own remaining scroll viewport. The Host consumes the keyboard inset once across both regions. The SDK form, submission/callback logic, public declarations and release baseline are unchanged.

- Targeted API 37 instrumentation: `MobileIntegrationTest#compactViewportExpandedDiagnosticsKeepsFeedbackActionsReachable`, **PASS** (15.609 s). It uses the real Host composable and integration owner inside bounded landscape/portrait viewports with font scale 2.0 (without changing device settings), independently scrolls the chrome and form, requires displayed nodes and touch actions, expands the timeline, delivers a real duplicate VIEW, edits a draft, checks disabled Submit/Close and Back during Pending, reaches Retry after failure, reaches success/Close and Integration controls, and confirms Submitted/Cancelled outcomes. That is a constrained-layout test, not a claim of real IME visibility.
- Real device walkthrough, API 37, original reproduction size and font scale 2.0 in landscape: expanded timeline and duplicate VIEW retained the form. Physical swipes reached rating/comment; actual IME opened (`mInputShown=true`). While IME remained visible, independent swipes exposed the duplicate notice, Integration controls, Submit and Close. Tapping Submit with the keyboard open reached success and the Close action; IME closed.
- Real device walkthrough, same size and font scale 2.0 in portrait: expanded timeline and duplicate VIEW left both scroll regions available. Actual IME opened, synthetic comment was entered, and physical swipes reached the notice, Integration controls, Submit and Close while the IME was visible. Opening controls and returning preserved the draft; the pre-existing timeline-collapse behavior on leaving and returning to the form was unchanged.
- Normal font scale 1.0 / physical size walkthrough: landscape rotation/configuration change retained the synthetic draft and displayed the form, diagnostic timeline toggle and Integration controls; the expanded timeline remained visible after returning from background. Normal portrait and existing rotation/state/attempt checks are also covered by the standard suite.

The dedicated AVD size override was removed and original font scale (1.0), density (420), user rotation (0) and auto-rotation (1) were verified restored after manual checks. These are reachability and integration observations for the tested configurations; they do not constitute a comprehensive accessibility audit or a full Cartesian matrix of every state, viewport and keyboard variant. API 23/35 device execution and the independent release matrix are not part of this follow-up.


An initial full regression on the corrected layout stopped in the last group: SDK/local/HTTP/mobile passed (including the new compact-viewport test; HTTP had the expected skip), but `MobileIntegrationAccessTest#logoutInAnotherTaskRevokesPendingRequestAndClearsSharedSession` timed out waiting for the Pending message immediately after Submit. The unchanged targeted method passed independently (8.284 s). The access-test action helper was strengthened to scroll into view before asserting displayed/enabled and injecting an actual touch. The access group then passed in isolation, but another full regression reported the same method failing at the displayed assertion for Submit before any touch. Both full runs were rejected by the strict gate; neither is considered a PASS.

The intermittent pre-touch failure is consistent with a changing keyboard/focus viewport after text entry in the test environment; the exact cause was not established. The access tests test cross-task Pending revocation, not IME behavior. They now explicitly hide the IME via the window inset controller (not SDK Back) and wait until it is no longer reported visible before the Submit touch in both Pending access scenarios. The original Pending/revocation assertions and timeouts remain unchanged. The separate compact-layout oracle and real keyboard walkthroughs above cover the viewport concern independently.


The subsequent full `verify.sh --offline --emulator emulator-5554 Medium_Phone_API_37.0` completed with exit 0 and the complete five-group proof: **36 device PASS, 1 expected API-gated SKIP, 0 FAIL** (7 SDK, 4 local Host, 8 HTTP + 1 SKIP, 6 mobile, 11 access). The offline gate tests reported 23 PASS, JVM XML reported 29 PASS / 0 FAIL / 0 SKIP, both Host build variants and SDK/test artifacts assembled, and Lint reported 0 errors / 11 warnings. The viewport result and final run are confirmed; repeated-run stability beyond these observed attempts is not claimed.
