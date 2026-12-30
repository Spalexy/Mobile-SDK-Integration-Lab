# Feedback flow requirements

**Draft for review.** Stage 1 assumes a single foreground interaction with the host alive. The dismissal rule in SDK-02, the failure outcome in SDK-04, and the 1,000-character limit in SDK-06 are confirmed. An interaction starts when the host opens the form and ends when the user returns to the host.

## Stage 1 — functional requirements

| ID | Owner | Acceptance criteria |
| --- | --- | --- |
| HOST-01 | Host app | On a fresh launch, the host shows a feedback action and no previous result. Activating it opens one SDK form. Repeated taps cannot stack forms. |
| SDK-01 | SDK | A new form has no rating and an empty comment. Submit is disabled. Selecting any integer from 1 through 5 enables Submit. Changing the rating replaces the selection. An empty comment is valid. |
| SDK-02 | SDK | Submit passes the current rating and comment to the local simulator once. While pending, the form shows progress, keeps the input visible, and blocks edits, further submissions, and dismissal, including Android Back. |
| SDK-03 | SDK | On simulated success, the form shows a success message and prevents further submission. Closing it or pressing Back returns `Submitted`. |
| SDK-04 | SDK | On simulated failure, the form shows an error and keeps both inputs editable. Retry submits the current values. The host receives no result while the form remains open. Closing or pressing Back after a failed attempt returns `Failed` unless a retry succeeded. |
| SDK-05 | SDK | Closing the form or pressing Back before the first submission returns `Cancelled`. The simulator receives zero requests. |
| SDK-06 | SDK | The optional comment accepts up to 1,000 characters, inclusive, for both Submit and Retry. The field rejects edits that would exceed the limit, preserves the previous text, and shows the limit. |
| HOST-02 | Host app and SDK | Each completed interaction delivers exactly one result. The host shows the latest outcome and a running result count for the current app launch. Reopening clears the displayed outcome, preserves the count, and starts a fresh form. |

**Confirmed counting rule for SDK-06.** Count each extended grapheme cluster as one character. A composite emoji such as 👩🏽‍💻 counts as one character toward the 1,000-character limit.

**Working assumption for SDK-06.** Reject an oversized paste as a whole.

### Walkthrough

Start with a fresh host launch for each row. The proposed simulator has two repeatable presets, **success** and **fail once then succeed**. Each form opening resets the preset's attempt counter. A development setting is sufficient for Stage 1. Inspect call counts and submitted values in memory at the simulator boundary while the form is open.

| Preset | Actions | Expected observation |
| --- | --- | --- |
| Success | Open the form, choose 1, change to 5, leave the comment empty, and tap Submit twice during the delay. Close the success screen. | One simulator call with rating 5 and an empty comment. The host shows `Submitted` and count 1. |
| Success | Choose 4 and enter 999 copies of `a`. Paste 👩🏽‍💻, then try to append `b`. Submit. | Submit is enabled at 999 and 1,000. The complete emoji fits as character 1,000. The field rejects `b` and shows the limit. The simulator receives all 999 letters followed by the intact emoji. |
| Fail once then succeed | Submit 4 with an empty comment. After the error, paste 1,001 characters, then paste 1,000 and retry. | The first paste leaves the field empty and shows the limit. Retry sends exactly the 1,000 characters from the second paste. |
| Either | Enter a comment without a rating, check Submit, then press Back. | Submit stays disabled. The host shows `Cancelled` and count 1. |
| Fail once then succeed | Submit 2 and “Demo A”. After the error, change the comment to “Demo B”, retry, and close after success. | The error screen retains 2 and “Demo A”. The second call carries 2 and “Demo B”. The host shows only `Submitted` and count 1. |
| Fail once then succeed | Submit 3, close after the error, reopen, then press Back. | The host first shows `Failed` and count 1. The reopened form is blank. Returning shows `Cancelled` and count 2. |

## Stage 1 — quality requirements

| ID | Acceptance criteria |
| --- | --- |
| QA-01 | Both presets work in airplane mode. The simulator uses a one-second delay per attempt and returns the configured outcome locally. The demo makes no network requests. |
| QA-02 | Feedback stays in memory for the active interaction. Neither component writes comments to logs or persistent storage. The host receives only the outcome. |
| QA-03 | With TalkBack enabled, each rating announces its value and selection state. Submit, Retry, and Close have accessible names. Progress, success, and error are distinguishable without color. |
| QA-04 | The SDK builds independently of the host module and references no host classes or resources. |

## Later risks and candidate requirements

Stages 4–9 are a planning window. Individual release assignments remain open. These candidates are outside Stage 1 acceptance.

| ID | Risk | Candidate requirement for Stages 4–9 |
| --- | --- | --- |
| FUT-01 | Duplicate feedback after a timeout | Define API acknowledgement and idempotency so retrying an uncertain request creates at most one record. |
| FUT-02 | Entry points disagree about availability | Apply the same host feature flag to direct launches and deep links. Define a fallback for unavailable remote config and reject malformed links. |
| FUT-03 | Misleading analytics or exposed input | Emit each terminal event once per interaction and exclude comment text from analytics. |
| FUT-04 | Drafts cross user sessions | Isolate local drafts by user and prevent a late result from reaching a different signed-in session. |
| FUT-05 | Lifecycle changes repeat submissions | Define recovery after rotation and process recreation. Restoring a screen must not resubmit feedback automatically. |
| FUT-06 | Independent host and SDK releases break integration | Identify supported host and AAR version pairs and verify launch and result handling for each pair. |
