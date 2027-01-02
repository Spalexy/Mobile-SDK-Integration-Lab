# Stage 4 — HTTP and failure recovery

On Android API 24 or later, the debug Host App offers a distinct Loopback HTTP mode with synthetic feedback. The default local simulator and its offline contract still apply to stages 1–3. The SDK takes only a numeric IPv4 loopback target. The debug Host App supplies the socket permission and a cleartext exception for that address. Release Host App and API 23 use local simulation.

| ID | Acceptance criterion | Risk |
| --- | --- | --- |
| HTTP-01 | POST a rating and optional comment to a loopback fixture. Only HTTP 200 with the canonical receipt JSON completes successfully. Slow responses show Pending. | False success, blocked UI |
| HTTP-02 | 400, 401 and fixture 500 retain the draft and allow edits and manual retry. The fixture rejects before writing. No automatic retries. | Draft loss, hidden retry |
| HTTP-03 | Fixture 429 returns Retry-After in integer seconds. The SDK disables retry until the monotonic deadline while keeping definitive failures editable. Unusable or excessive values disable retry for the interaction. | Retry storm |
| HTTP-04 | Timeout, disconnect or invalid receipt retain the draft and lock its payload. Retry sends the same key and payload. The fixture accepts at most one write per key and returns the receipt on replay. Closing explicitly ends this guarantee. | Duplicate records, changed payload |
| HTTP-05 | Pending blocks edits, dismissal and repeat taps. Only the matching attempt changes state. The host gets one terminal outcome on close. | Duplicate sends or callbacks |
| HTTP-06 | No external network route, redirects, proxy, real credentials, persistent draft or key storage, or payload/key in diagnostics. | Privacy, overly broad permissions |

## Wire contract

POST `/feedback/<fixture>` with URL-encoded `rating` and `comment`, plus an ephemeral `Idempotency-Key` header. A successful fixture receipt is the fixed JSON object `{"status":"accepted"}`. RFC 8259 JSON whitespace (space U+0020, tab U+0009, line feed U+000A and carriage return U+000D) may appear around the object and between its tokens. Other Unicode whitespace such as U+00A0 or U+000B, extra members or trailing data, any other status value, malformed JSON and empty bodies are invalid. The client bounds the receipt read to fewer than 64 bytes and treats 64 bytes or more as invalid. The SDK uses a three second total call deadline. Fixture 429 uses a two second retry window, and the SDK accepts integer windows from 0 through 60 seconds.

An invalid receipt or transport failure is ambiguous even if it happened before a write. After ambiguity, the draft stays locked until a valid receipt or close, including when a later response reports another failure. A failed attempt before any ambiguity permits editing, and a changed payload gets a fresh key. Replay protection is scoped to the current form and in-memory demo server. Closing an unresolved form may leave a record already accepted by the fixture. A new form is a new logical submission.

The fixture binds to 127.0.0.1 on an ephemeral port and uses only synthetic data. The server counts writes in memory. Backend durability, authentication, account isolation and recovery across process death belong to later stages.
