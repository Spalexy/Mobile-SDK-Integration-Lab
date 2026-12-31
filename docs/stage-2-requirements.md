# Stage 2 · Integration Playground

**Approved for implementation.** The seven criteria below are the Stage 2 acceptance baseline.

The Playground lets a reviewer run repeatable feedback scenarios in the Android Host App and inspect the SDK state, local submission attempts, and terminal result delivery. It builds on the [Stage 1 integration contract](integration-contract.md). Stage 1 recorded 12 of 12 requirements passing on API 37, with 11 JVM tests and 6 instrumented tests. All 6 instrumented tests also passed on API 23 and 35, and test clipboard isolation is resolved with an in-memory clipboard in the [Stage 1 report](stage-1-verification.md).

## Scope and ownership

The Host App owns scenario controls, the diagnostics panel, and the running count of results received. The SDK owns the feedback form, input validation, simulator, and result delivery. Only the diagnostic metadata specified in PG-04 may cross the boundary in diagnostic events. The existing terminal result callback remains separate. The SDK continues to build independently of the Host App.

For the Playground, call `FeedbackSdk.open(scenario, onDiagnostic, onResult)` and render the accepted interaction with `FeedbackContent`. Treat `onDiagnostic` as an observer. It receives events synchronously on the main thread, including the first events before `open` returns. Allocate a fresh timeline before calling `open` and display it only if the interaction is accepted. Record the host callback in `onResult`.

Stage 2 uses synthetic inputs and local simulation, including in airplane mode. Backend integration, network retries and idempotency, feature flags, analytics, and recovery after activity or process recreation are outside this stage. Stage 1 behavior still applies to the live host and its active form.

## Acceptance criteria

| ID | Risk | Observable acceptance criteria |
| --- | --- | --- |
| PG-01 | Scenario changes during a run | Before opening the form, the host offers **Success**, **Always fail**, and **Fail once, then succeed** and a delay of **250 ms**, **1 s**, or **5 s**. Defaults are Success and 1 s. Opening captures the selected preset and delay for the entire interaction, including retries. Scenario controls are disabled or absent while the form is open. |
| PG-02 | Retry or cancel produces the wrong outcome | Success succeeds on every accepted attempt. Always fail fails on every attempt and keeps the input editable after each failure. Fail once, then succeed fails on the first accepted attempt in each interaction. The next accepted attempt succeeds. Closing before the first attempt returns `Cancelled` with zero attempts. Closing after a failed attempt returns `Failed`. Closing after success returns `Submitted`. |
| PG-03 | Duplicate or premature calls | An accepted Submit or Retry starts one local attempt and enters Pending. The simulator schedules completion no earlier than the configured delay. During Pending, the draft remains visible and editing, further submission, and dismissal via Close or Back are blocked. There is no terminal callback while the form is open. Closing an eligible form delivers exactly one callback and increments the host result count once. Duplicate or stale completion events cannot affect a closed or later interaction. |
| PG-04 | Diagnostics hide or misrepresent what happened | A compact diagnostics summary is available while the form is open and after it closes. An expandable timeline lists events in order of occurrence, oldest first. It shows interaction open, SDK state changes, accepted attempt start and completion, form close, and terminal result received by the host. Each entry has a sequence number and may include elapsed time, attempt number, and a state or outcome enum. A callback entry appears only when the host receives it. Ignored taps do not increase the attempt count. |
| PG-05 | Counters leak across runs | The summary shows accepted attempts and terminal callbacks for the current interaction while it is open and for the last interaction after close. A new open resets both counters and the timeline, clears the previous outcome, and starts a blank form. It preserves the selected setup and the host's running result count. **Clear diagnostics** is available only while no form is open and removes the last interaction's summary and timeline. It preserves scenario settings, the latest outcome, and the host count. Restarting the app starts with defaults, an empty panel, and host count zero. |
| PG-06 | Diagnostic data leaks or grows without bound | Keep at most the latest **50** events for the current or last interaction in memory. Drop oldest entries on overflow and display the dropped count. Event sequence numbers and attempt and callback counters remain accurate. Events, logs, and storage contain no rating, comment, draft, payload, identifiers tied to a user, or free-form diagnostic data. The flow and diagnostics work in airplane mode. |
| PG-07 | Tests bypass the actual integration | Instrumented tests launch the real Host App, select scenarios using its controls, open the actual SDK form, and assert the diagnostics and host outcome. Cover success, always fail across a retry, fail once then successful retry, cancellation before submit, rapid repeat taps and Back during Pending, and replay or clear without restarting the app. Use state-based waits with a timeout. JVM tests cover preset rules, stale completion, counter resets, and the timeline cap. |

### Expected counters at the end of a run

Each row starts a fresh interaction. The host count is cumulative across rows if they run in the same app launch.

| Run | Accepted attempts | Terminal callbacks | Host result on close |
| --- | ---: | ---: | --- |
| Success | 1 | 1 | Submitted |
| Always fail, retry once, then close | 2 | 1 | Failed |
| Fail once, then retry successfully | 2 | 1 | Submitted |
| Close or Back before submitting | 0 | 1 | Cancelled |

## Implementation plan

| Step | Work | Suggested model type |
| --- | --- | --- |
| 1 | Define the scenario configuration and typed event contract. Decide which existing transitions emit events and document the host boundary. | Reasoning model for API and state design |
| 2 | Extend the local simulator and connect the event stream. Add JVM tests for delay configuration, retries, stale completions, and single terminal delivery. | Coding model for Kotlin implementation |
| 3 | Add scenario controls, live diagnostics, clear and replay behavior, and bounded event storage. | Coding model for Compose integration |
| 4 | Add real Host App instrumentation tests and run the Stage 1 regression suite. Record the tested API levels and open results. | Coding model for Android test execution |
| 5 | Review ownership, callback timing, event privacy, and evidence against PG-01 through PG-07. | Reasoning model for independent QA review |

## Approved decisions

- Use preset delays of 250 ms, 1 s, and 5 s with a 1 s default. The 5 s preset gives a reviewer time to try Back and repeated taps.
- Show a compact live summary and an expandable timeline for only the current or last interaction. Retain the latest 50 events in memory.
- Keep **Clear diagnostics** separate from replay. Opening the same setup again is the replay action. Clear leaves the host result count and previous outcome visible.
