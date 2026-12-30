# Host app and Feedback SDK integration contract

## Stage 1 API and ownership

The host creates one `FeedbackSdk` per foreground host. It calls `open(onResult)` on Android's main thread. A non-null `FeedbackInteraction` starts a fresh flow. A null return means the current interaction is still open and the host keeps presenting it. The SDK's internal Compose form renders that interaction and dispatches attempts to an SDK submission adapter. The host owns the launch action, navigation, latest outcome, and result count.

The SDK owns the form state, submission attempts, and the result callback. The form and submission adapter must dispatch all events, including completion, on the main thread. The form routes Close and Android Back through the same transition. The callback runs synchronously after the SDK marks the interaction closed and releases its active slot. The host removes the form and displays the outcome in the same callback. The callback receives only a `FeedbackResult`.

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

Editing and Failed accept draft changes. Submit requires a selected rating. Only the current attempt can complete Pending. Duplicate completions and completions from an earlier attempt or interaction have no effect. The SDK emits a result once on close and clears its reference to the draft and callback.

## Verification and remaining work

- HOST-01 and HOST-02 require a single open interaction and one result per close. The host screen still needs to present the form and track results.
- SDK-01 through SDK-05 cover rating selection, submission gating, and the three exit paths. The unit tests exercise the model with explicit completion events.
- The model validates proposed comment edits with ICU4J grapheme boundaries on all supported Android versions (SDK-06). The form keeps the last accepted value, including its selection, when a proposed edit exceeds the limit. It displays the count and a limit message. Verify TalkBack behavior on a device (QA-03).
- The local simulator supplies completion events on the main looper after a one-second delay (QA-01). The default scheduler has a device test. Attempt snapshots are in memory for submission only. The adapter must release the snapshot after processing and keep input out of logs and persistent storage (QA-02).
- The Stage 1 contract assumes a live foreground host. Recreation and session changes are tracked under FUT-04 and FUT-05.

### Emulator checks for scrolling and Back

Paste a comment with many line breaks. Check that the field scrolls within four visible lines and the form can scroll to its actions with the keyboard open. Confirm that pasting beyond 1,000 grapheme clusters leaves the previous text intact.

With the keyboard open, try Android Back using both gesture and button navigation. Back may first dismiss the keyboard. When delivered to the form, Back follows the same transition as Close. Submit from a focused comment field and check that the keyboard hides and Back leaves the form open during Pending. After a failed attempt, refocus the field, edit the draft, and retry. Confirm that Retry hides the keyboard and submits the updated draft.

On a device or emulator already in airplane mode, run `./gradlew :feedback-sdk:connectedDebugAndroidTest` with the build dependencies available on the development machine. Check that the scheduler test receives one success callback on the main looper after at least one second. After host integration, repeat the success and fail-once-then-retry walkthroughs from the requirements on that device.

See [feedback flow requirements](requirements.md) for the full criteria.
