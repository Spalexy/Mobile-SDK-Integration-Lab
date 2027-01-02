"""Fail-closed gate for this project's AndroidJUnitRunner raw protocol."""
import argparse
import re
import sys
from dataclasses import dataclass

SDK = "dev.mobilesdklab.feedback."
HOST = "dev.mobilesdklab.host."
PASS = "PASS"
SKIP = "SKIP"
RELEASE_TEST = HOST + "ReleaseCompatibilityTest#bundledSdkVersionOpensFormAndReturnsOneSubmittedResult"
FALLBACK = "buildsWithoutHttpCapabilityOfferWorkingLocalFallback"
FALLBACK_REASON = "API >= 24 debug uses loopback HTTP; fallback is an API 23/release check"
METHODS = {
    SDK + "FeedbackFormUiTest": (
        "changedRatingSubmitsOnceAndBackKeepsPendingFormOpen",
        "commentWithoutRatingCannotSubmitAndBackCancelsWithoutAttempt",
        "retryUsesEditedCommentAndDeliversOnlySuccessOnClose",
        "compositeEmojiFitsAtLimitAndNextEditIsRejected",
        "oversizedPasteIsRejectedAndRetryUsesAcceptedPaste",
    ),
    SDK + "LocalFeedbackSchedulerTest": (
        "defaultSchedulerDeliversOneResultOnMainLooperAfterDelay",
        "configuredDelaysApplyToInitialAttemptAndRetryOnMainLooper",
    ),
    HOST + "PlaygroundTest": (
        "delayedSuccessBlocksDuplicateSubmitAndBackUntilOneResultOnClose",
        "alwaysFailFailsBothAttemptsThenReportsFailureOnce",
        "failOnceReplayResetsScenarioAndClearKeepsOutcomeAndHostCount",
        "backBeforeSubmitReportsCancellationWithoutAttempt",
    ),
    HOST + "HttpPlaygroundTest": (
        "invalidReceiptKeepsDraftAndReplayReportsOneResult",
        "nonJsonWhitespaceReceiptKeepsPayloadLockedUntilRetryAndClose",
        "pendingTimeoutBlocksDuplicateTapAndBackThenRetriesSameDraft",
        "slowSuccessShowsPendingAndReturnsOneOutcomeOnClose",
        "definitiveHttpFailuresKeepDraftEditableAndReportFailureOnce",
        "rateLimitRequiresWaitingAndManualRetry",
        "disconnectReplaysAndTimelineOmitsSyntheticDraft",
        "cleartextPolicyAllowsOnlyConfiguredLoopbackWithoutSendingExternalTraffic",
        FALLBACK,
    ),
    HOST + "MobileIntegrationTest": (
        "coldLinkOpensAndWarmDuplicateKeepsTheDraft",
        "warmLinkFromControlsOpensVisibleFormOnlyWhenEntryIsAccepted",
        "disablingRevokesOpenFormAndUnavailableUsesTheDefaultForBothEntries",
        "switchDuringPendingAndLogoutClearTheSessionAndIgnoreDelayedWork",
        "rotationAndBackgroundRetainDraftAndDoNotRestartPending",
        "analyticsIsOrderedAndFailureDoesNotAffectSubmission",
        "compactViewportExpandedDiagnosticsKeepsFeedbackActionsReachable",
    ),
    HOST + "MobileIntegrationAccessTest": (
        "newTaskLinkCannotBypassLogout",
        "newTaskLinkCannotBypassDisabledConfig",
        "newTaskLinkCannotBypassLogoutAndDisabledTogether",
        "newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn",
        "disablingPendingRequestInAnotherTaskRevokesSharedFormAndIgnoresCompletion",
        "logoutInAnotherTaskRevokesPendingRequestAndClearsSharedSession",
        "restoringSessionAndConfigAllowsNewTaskLinkAgain",
        "integrationControlsStayWithTheirTaskAndShareTheActiveForm",
        "newLinkInAnotherTaskOpensFormWithoutChangingOriginalControls",
        "lastActivityDestroyedInSameProcessLinkCannotBypassLogout",
        "lastActivityDestroyedInSameProcessLinkCannotBypassDisabledConfig",
        "lastActivityDestroyedInSameProcessLinkCannotBypassBothGates",
    ),
}


@dataclass(frozen=True)
class Suite:
    name: str
    build: str
    runner: str
    selector: str
    expected: dict


def plan(api):
    if api < 23:
        raise ValueError("Android API 23+ required")
    specs = [
        ("sdk", "uiTest", SDK, ("FeedbackFormUiTest", "LocalFeedbackSchedulerTest")),
        ("local", "debug", HOST, ("PlaygroundTest",)),
        ("http", "debug", HOST, ("HttpPlaygroundTest",)),
        ("mobile", "debug", HOST, ("MobileIntegrationTest",)),
        ("access", "debug", HOST, ("MobileIntegrationAccessTest",)),
    ]
    suites = []
    for name, build, package, classes in specs:
        classes = tuple(package + cls for cls in classes)
        selector = ",".join(classes)
        expected = {
            cls + "#" + method: PASS
            for cls in classes
            for method in METHODS[cls]
        }
        if len(expected) != sum(len(METHODS[cls]) for cls in classes):
            raise ValueError("duplicate IDs in expected catalog")
        if name == "http":
            fallback = classes[0] + "#" + FALLBACK
            if api == 23:
                selector = fallback
                expected = {fallback: PASS}
            else:
                expected[fallback] = SKIP
        suites.append(Suite(name, build, package + "test", selector, expected))
    return suites


STATUS = "INSTRUMENTATION_STATUS: "
STATUS_CODE = "INSTRUMENTATION_STATUS_CODE: "
RESULT = "INSTRUMENTATION_RESULT: "
CODE = "INSTRUMENTATION_CODE: "
FAIL_TEXT = re.compile(r"FAILURES!!!|Tests run:|Process crashed|INSTRUMENTATION_FAILED|FATAL EXCEPTION|onError:")


def validate(raw, expected):
    """Require exactly one start and valid end for every expected test, plus clean run end."""
    total = len(expected)
    if not total or not raw.strip():
        raise ValueError("empty test plan or instrumentation output")
    seen = {}
    active = None
    fields = {}
    continuation = None
    result_stream = None
    done = False

    def require(condition, reason):
        if not condition:
            raise ValueError(reason)

    for line in raw.splitlines():
        if done:
            require(not line.strip(), "data after terminal instrumentation code")
            continue
        require(not FAIL_TEXT.search(line), "runner reported failure or crash")
        if line.startswith(STATUS):
            require(result_stream is None, "test status after result")
            key, sep, value = line[len(STATUS):].partition("=")
            require(sep and key in ("class", "test", "current", "numtests", "id", "stream", "stack"),
                    "unknown or malformed status field")
            require(key not in fields, "duplicate status field: " + key)
            fields[key] = value
            continuation = key
        elif line.startswith(STATUS_CODE):
            require(result_stream is None, "test status after result")
            code = line[len(STATUS_CODE):]
            require(set(fields) >= {"class", "test", "current", "numtests", "id", "stream"},
                    "incomplete test status bundle")
            test_id = fields["class"] + "#" + fields["test"]
            require(fields["id"] == "AndroidJUnitRunner", "unexpected runner ID")
            require(test_id in expected, "unexpected test: " + test_id)
            require(fields["numtests"] == str(total), "runner numtests disagrees with expected catalog")
            require(fields["current"] == str(len(seen) + 1), "invalid or out-of-order current index")
            if code == "1":
                require(active is None, "overlapping test starts")
                require(test_id not in seen, "duplicate test: " + test_id)
                require("stack" not in fields, "unexpected stack on test start")
                active = test_id
            else:
                require(active == test_id, "test completion without matching start: " + test_id)
                if code == "0":
                    require("stack" not in fields, "unexpected stack on passing test")
                    require(expected[test_id] == PASS, "expected policy skip but test passed: " + test_id)
                    seen[test_id] = PASS
                elif code == "-4":
                    require(expected[test_id] == SKIP, "unexpected assumption skip: " + test_id)
                    require(fields.get("stack", "").startswith("org.junit.AssumptionViolatedException:"),
                            "missing expected assumption exception: " + test_id)
                    seen[test_id] = SKIP
                else:
                    raise ValueError("test reported disallowed code " + code + ": " + test_id)
                active = None
            fields = {}
            continuation = None
        elif line.startswith(RESULT):
            require(not fields and active is None, "incomplete test before run result")
            require(result_stream is None, "duplicate run result")
            require(line[len(RESULT):].startswith("stream="), "unexpected instrumentation result field")
            result_stream = [line[len(RESULT) + len("stream="):]]
            continuation = None
        elif line.startswith(CODE):
            require(result_stream is not None and not fields and active is None,
                    "terminal code without completed result")
            require(line[len(CODE):] == "-1", "unsuccessful terminal instrumentation code")
            require(seen == expected, "missing or mismatched expected tests")
            summary = "OK ({} test{})".format(total, "" if total == 1 else "s")
            nonempty = [part for part in result_stream if part.strip()]
            require(len(nonempty) == 2 and re.fullmatch(r"Time: [0-9]+(?:\.[0-9]+)?", nonempty[0])
                    and nonempty[1] == summary, "missing or inconsistent final JUnit summary")
            done = True
        elif line.startswith("INSTRUMENTATION_"):
            raise ValueError("unknown or malformed instrumentation protocol")
        elif result_stream is not None:
            result_stream.append(line)
        elif continuation in ("stream", "stack"):
            # These two fields may contain multiline human output. Other fields may not.
            continue
        else:
            require(not line.strip(), "unexpected text outside instrumentation bundle")
    require(done, "missing terminal instrumentation code")
    return seen


def render(suite, results):
    lines = []
    for test_id, status in sorted(results.items()):
        reason = " — " + FALLBACK_REASON if status == SKIP else ""
        lines.append(status + " " + test_id + reason)
    lines.append("Gate {} ({}): {} PASS, {} SKIP, 0 FAIL".format(
        suite.name, suite.build, list(results.values()).count(PASS), list(results.values()).count(SKIP)))
    return lines


def summarize(transcript, suites):
    # Require a complete, ordered transcript of all successful per-suite checks.
    # An omitted suite must not be hidden by totals derived from the catalog.
    lines = transcript.splitlines()
    expected_lines = [line for suite in suites for line in render(suite, suite.expected)]
    if lines != expected_lines:
        raise ValueError("incomplete or inconsistent validated suite transcript")
    statuses = [line.split(" ", 1)[0] for line in lines]
    return "Instrumentation total: {} PASS, {} SKIP, 0 FAIL".format(
        statuses.count(PASS), statuses.count(SKIP))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("plan", "check", "summary", "release-check"))
    parser.add_argument("--api", type=int)
    parser.add_argument("--suite")
    parser.add_argument("--build")
    args = parser.parse_args()
    try:
        if args.action == "release-check":
            validate(sys.stdin.read(), {RELEASE_TEST: PASS})
            return 0
        if args.api is None:
            parser.error("--api is required for plan, check and summary")
        suites = plan(args.api)
        if args.action == "plan":
            for s in suites:
                print("|".join((s.name, s.build, s.runner, s.selector)))
        elif args.action == "summary":
            print(summarize(sys.stdin.read(), suites))
        else:
            suite = next((s for s in suites if s.name == args.suite and s.build == args.build), None)
            if suite is None:
                raise ValueError("unexpected suite or build")
            results = validate(sys.stdin.read(), suite.expected)
            print("\n".join(render(suite, results)))
    except ValueError as exc:
        print("Instrumentation gate rejected: " + str(exc), file=sys.stderr)
        return 4
    return 0


if __name__ == "__main__":
    sys.exit(main())
