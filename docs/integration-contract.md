# Host app and Feedback SDK integration contract

## Stage 1 API and ownership

The host creates one `FeedbackSdk` per foreground host. It calls `open(onResult)` on Android's main thread. A non-null `FeedbackInteraction` starts a fresh flow. A null return means the current interaction is still open and the host keeps presenting it. The host renders `FeedbackContent` with the interaction and a demo `FeedbackPreset`. The SDK keeps one local simulator per interaction while the content is mounted and passes attempts internally. The host owns the launch action, navigation, latest outcome, and result count.

The SDK owns the form state, submission attempts, and the result callback. The form and submission adapter must dispatch all events, including completion, on the main thread. The form routes Close and Android Back through the same transition. The callback runs synchronously after the SDK marks the interaction closed and releases its active slot. The host removes the form and displays the outcome in the same callback. The callback receives only a `FeedbackResult`.

## Stage 2 simulation and diagnostics

Call `open(scenario, onDiagnostic, onResult)` to capture the `SimulationPreset` and delay when the SDK accepts the interaction. Its configuration takes precedence over the legacy preset parameter to `FeedbackContent`. The same configuration applies to retries. The original `open(onResult)` path still uses the two-value `FeedbackPreset` from `FeedbackContent` and a one-second delay.

The diagnostic observer receives typed metadata synchronously on the main thread. The first notifications can arrive before `open` returns. Each notification is best effort. An `Exception` thrown by that observer is discarded and the interaction continues through later notifications and the separate result callback. Fatal JVM errors propagate. The observer receives no ratings, comments, or payloads.

## Stage 4 loopback HTTP

Use `open(LoopbackFeedbackEndpoint(port, fixture), onDiagnostic, onResult)` to select HTTP for one interaction and present it with the same `FeedbackContent`. The SDK sends requests on a worker and completes the matching attempt on main. Diagnostic events still carry only interaction metadata and success or failure. The local overloads and their offline contract still apply.

HTTP failures extend the Failed transition below. A supported 429 response gates Retry until its deadline, and an ambiguous response keeps the draft visible and locks edits while allowing replay. The SDK retains the same key and payload for that replay. See [Stage 4 requirements](stage-4-requirements.md) for the wire and retry contract.

## Stage 6 Host revocation

The Host can call `FeedbackSdk.abandon(interaction)` on the main thread to revoke the owned form after losing access or changing synthetic session. The SDK invalidates the current attempt, clears the draft and callback references, and releases the slot. It cancels the local completion or the HTTP call where possible. The abandoned form sends no diagnostic or terminal result, and a stale completion cannot reopen it. A request already accepted by the server can remain recorded.

The Host keeps the live SDK instance in its Activity ViewModel through configuration changes. See the [mobile integration contract](stage-6-requirements.md) for entry routing, process recreation and analytics.

## Stage 7 versioning and compatibility

The SDK publishes as `dev.mobilesdklab:feedback-sdk:<version>` to the repository-local Maven directory. Release `1.0.0` is built from the frozen `release-baselines/feedback-sdk-1.0.0/` snapshot with `publishReleasePublicationToLocalRepository`; release `1.1.0` is built from `feedback-sdk/` with `:feedback-sdk:publishReleasePublicationToLocalRepository`. `FeedbackSdk.VERSION` reports the version embedded in the selected artifact, and the Host reads that value without depending on Host internals. `settings.gradle.kts` content filters make local Maven the only repository for group `dev.mobilesdklab`; `useMavenSdk=true` switches the Host dependency from the Gradle project to the published AAR.

SDK `1.1.0` preserves all public `1.0.0` declarations and adds one backward-compatible overload: `FeedbackSdk.openWithInitialRating(scenario, initialRating, onDiagnostic, onResult)`. It accepts a rating from 1 to 5 and pre-selects it for the new interaction. The original overloads, `FeedbackContent`, result and diagnostic types, and callback semantics are unchanged, so Host `1.0.0` integration code remains compatible with SDK `1.1.0`.

Supported releases currently pair Host `1.0.0` (`versionCode` 1) and `1.1.0` (`versionCode` 2) with SDK `1.0.0` and `1.1.0`. See the [Stage 7 requirements](stage-7-requirements.md) and [verification report](stage-7-verification.md) for the tested matrix and local update and rollback procedure.

## State transitions

| Current state | Event | Outcome |
| --- | --- | --- |
| Editing | Submit with a rating from 1 to 5 | Enter Pending and return one attempt with the accepted inputs. |
| Editing | Close | Close and deliver `Cancelled`. |
| Pending | Matching attempt succeeds | Enter Succeeded. |
| Pending | Matching attempt fails | Enter Failed and keep the draft. |
| Pending | Edit, Submit, or Close | Keep the state and draft. |
| Failed | Retry | Enter Pending with a new attempt using the current draft. |
| Failed | Close | Close and deliver `Failed`. |
| Succeeded | Close | Close and deliver `Submitted`. |
| Closed | Any event | Keep the interaction closed. |

Editing and definitive failure accept draft changes. Ambiguous HTTP delivery locks the draft until a valid receipt or close. Submit requires a selected rating. Only the current attempt can complete Pending. Duplicate completions and completions from an earlier attempt or interaction have no effect. The SDK emits a result once on close and clears its reference to the draft and callback.

## Verification and remaining work

- HOST-01 and HOST-02 require a single open interaction and one result per close. The host clears the latest outcome on an accepted open and increments the running count in the result callback.
- SDK-01 through SDK-05 cover rating selection, submission gating, and the three exit paths. The unit tests exercise the model with explicit completion events.
- The model validates proposed comment edits with ICU4J grapheme boundaries on all supported Android versions (SDK-06). The form preserves the last accepted value and selection after an oversized edit. It displays the count and a limit message.
- The form exposes labels and selected state for ratings, accessible action names, and visible text for progress, success, and error (QA-03).
- The local simulator supplies completion events on the main looper after a one-second delay (QA-01). The default scheduler has a device test. Attempt snapshots are in memory for submission only. The adapter must release the snapshot after processing and keep input out of logs and persistent storage (QA-02).
- The Stage 1 contract assumes a live foreground host. Recreation and session changes are tracked under FUT-04 and FUT-05.

### Emulator checks for scrolling and Back

Paste a comment with many line breaks. Check that the field scrolls within four visible lines and the form can scroll to its actions with the keyboard open. Confirm that pasting beyond 1,000 grapheme clusters leaves the previous text intact.

With the keyboard open, try Android Back using both gesture and button navigation. Back may first dismiss the keyboard. When delivered to the form, Back follows the same transition as Close. Submit from a focused comment field and check that the keyboard hides and Back leaves the form open during Pending. After a failed attempt, refocus the field, edit the draft, and retry. Confirm that Retry hides the keyboard and submits the updated draft.

On a device or emulator already in airplane mode, run `./gradlew :feedback-sdk:connectedUiTestAndroidTest` with the build dependencies available on the development machine. Check that the scheduler test receives one success callback on the main looper after at least one second. Repeat the success and fail-once-then-retry walkthroughs from the requirements on that device.

See [feedback flow requirements](requirements.md) for the full criteria.
