package dev.mobilesdklab.host

internal enum class HttpFixture(val route: String, val label: Int) {
    Success("success", R.string.http_success),
    Rejected("bad-request", R.string.http_bad_request),
    Unauthorized("unauthorized", R.string.http_unauthorized),
    RateLimited("rate-limited", R.string.http_rate_limited),
    Error("server-error", R.string.http_server_error),
    Timeout("timeout", R.string.http_timeout),
    InvalidReceipt("invalid-receipt", R.string.http_invalid_receipt),
    InvalidWhitespaceReceipt("invalid-whitespace-receipt", R.string.http_invalid_whitespace_receipt),
    Slow("slow", R.string.http_slow),
    Disconnect("disconnect", R.string.http_disconnect),
}
