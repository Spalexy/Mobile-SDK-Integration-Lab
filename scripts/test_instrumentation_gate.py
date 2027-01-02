"""Offline contract checks based on real AndroidJUnitRunner raw bundle structure."""
import subprocess
import sys
import unittest
from pathlib import Path

from instrumentation_gate import PASS, SKIP, FALLBACK, HOST, RELEASE_TEST, plan, render, summarize, validate

A = "demo.Foo#pass"
B = "demo.Foo#fallback"
EXPECTED = {A: PASS, B: SKIP}


def event(test_id, index, code, total=2, stack=None):
    cls, method = test_id.split("#")
    fields = [
        "class=" + cls,
        "current=" + str(index),
        "id=AndroidJUnitRunner",
        "numtests=" + str(total),
    ]
    if stack is not None:
        fields.append("stack=" + stack)
    fields += ["stream=" + ("." if code == 0 else ""), "test=" + method]
    return "\n".join("INSTRUMENTATION_STATUS: " + field for field in fields) + (
        "\nINSTRUMENTATION_STATUS_CODE: " + str(code) + "\n"
    )


def start(test_id, index, total=2):
    return event(test_id, index, 1, total)


def end(test_id, index, code=0, total=2):
    stack = None
    if code == -4:
        cls, method = test_id.split("#")
        stack = "org.junit.AssumptionViolatedException: got: <false>, expected: is <true>\n\tat " + cls + "." + method + "(Foo.kt:12)"
    return event(test_id, index, code, total, stack)


def terminal(total=2):
    return ("INSTRUMENTATION_RESULT: stream=\n\nTime: 3.035\n\nOK ({} test{})\n\n\n"
            "INSTRUMENTATION_CODE: -1\n").format(total, "" if total == 1 else "s")


A_EVENTS = start(A, 1) + end(A, 1)
B_EVENTS = start(B, 2) + end(B, 2, -4)
VALID = A_EVENTS + B_EVENTS + terminal()


class GateTests(unittest.TestCase):
    def reject(self, raw, message, expected=None):
        with self.assertRaisesRegex(ValueError, message):
            validate(raw, EXPECTED if expected is None else expected)

    def test_pass_and_expected_assumption_skip(self):
        self.assertEqual(validate(VALID, EXPECTED), EXPECTED)

    def test_order_independent_ids_with_sequential_indexes(self):
        raw = start(B, 1) + end(B, 1, -4) + start(A, 2) + end(A, 2) + terminal()
        self.assertEqual(validate(raw, EXPECTED), EXPECTED)

    def test_pass_only_single_test(self):
        raw = start(A, 1, 1) + end(A, 1, total=1) + terminal(1)
        self.assertEqual(validate(raw, {A: PASS}), {A: PASS})

    def test_release_cli_rejects_skip_and_wrong_test_even_with_ok_summary(self):
        gate = Path(__file__).with_name("instrumentation_gate.py")
        valid = start(RELEASE_TEST, 1, 1) + end(RELEASE_TEST, 1, total=1) + terminal(1)
        skipped = start(RELEASE_TEST, 1, 1) + end(RELEASE_TEST, 1, -4, total=1) + terminal(1)
        wrong = start(A, 1, 1) + end(A, 1, total=1) + terminal(1)
        for raw, code in ((valid, 0), (skipped, 4), (wrong, 4), (valid.rsplit("INSTRUMENTATION_CODE", 1)[0], 4)):
            result = subprocess.run([sys.executable, "-B", str(gate), "release-check"],
                                    input=raw, text=True, capture_output=True, check=False)
            self.assertEqual(result.returncode, code, result.stderr)

    def test_duplicate_id(self):
        raw = A_EVENTS + start(A, 2) + end(A, 2) + terminal()
        self.reject(raw, "duplicate test")

    def test_missing_id_even_with_positive_summary(self):
        self.reject(A_EVENTS + terminal(), "missing or mismatched")

    def test_unexpected_id_with_matching_count(self):
        self.reject(A_EVENTS + start("demo.Foo#surprise", 2) + end("demo.Foo#surprise", 2) + terminal(), "unexpected test")

    def test_overlapping_starts(self):
        self.reject(start(A, 1) + start(B, 1) + end(A, 1) + end(B, 2, -4) + terminal(), "overlapping")

    def test_completion_without_start(self):
        self.reject(end(A, 1) + B_EVENTS + terminal(), "without matching start")

    def test_completion_for_different_id(self):
        self.reject(start(A, 1) + end(B, 1, -4) + terminal(), "without matching start")

    def test_repeated_completion(self):
        self.reject(A_EVENTS + end(A, 2) + terminal(), "without matching start")

    def test_wrong_current_or_numtests(self):
        for field, value in (("current=1", "current=2"), ("numtests=2", "numtests=3")):
            with self.subTest(field=field):
                self.reject(VALID.replace(field, value, 1), "current index|numtests")

    def test_incomplete_or_duplicate_metadata(self):
        self.reject(VALID.replace("INSTRUMENTATION_STATUS: test=pass\n", "", 1), "incomplete")
        self.reject(VALID.replace("INSTRUMENTATION_STATUS: current=1", "INSTRUMENTATION_STATUS: current=1\nINSTRUMENTATION_STATUS: current=1", 1), "duplicate status")

    def test_unknown_metadata_or_runner(self):
        self.reject(VALID.replace("id=AndroidJUnitRunner", "id=Other", 1), "runner ID")
        self.reject(VALID.replace("current=1", "fake=1", 1), "unknown or malformed status")

    def test_unexpected_assumption_skip_and_mandatory_policy_skip(self):
        self.reject(start(A, 1) + end(A, 1, -4) + B_EVENTS + terminal(), "unexpected assumption skip")
        self.reject(A_EVENTS + start(B, 2) + end(B, 2) + terminal(), "expected policy skip")

    def test_skip_requires_assumption_exception(self):
        self.reject(A_EVENTS + start(B, 2) + event(B, 2, -4, stack="java.lang.Error") + terminal(), "missing expected assumption")

    def test_ignore_failure_error_and_unknown_status(self):
        for code in (-3, -2, -1, 2, 99):
            with self.subTest(code=code):
                self.reject(start(A, 1) + end(A, 1, code) + B_EVENTS + terminal(), "disallowed code")

    def test_zero_blank_and_truncated_result(self):
        self.reject("", "empty")
        self.reject(terminal(0), "missing or mismatched")
        self.reject(A_EVENTS + start(B, 2), "missing terminal")
        self.reject(A_EVENTS + start(B, 2) + terminal(), "incomplete test")

    def test_missing_duplicate_or_failed_terminal(self):
        self.reject(VALID.replace("INSTRUMENTATION_CODE: -1\n", ""), "missing terminal")
        self.reject(VALID + "INSTRUMENTATION_CODE: -1\n", "after terminal")
        self.reject(VALID.replace("INSTRUMENTATION_CODE: -1", "INSTRUMENTATION_CODE: 0"), "unsuccessful terminal")

    def test_wrong_summary_even_with_all_tests(self):
        self.reject(VALID.replace("OK (2 tests)", "OK (1 test)"), "summary")
        self.reject(VALID.replace("OK (2 tests)", "OK (2 tests)\nOK (2 tests)"), "summary")
        self.reject(VALID.replace("OK (2 tests)", "FAILURES!!!"), "failure")

    def test_crash_or_unexpected_result_field(self):
        self.reject(VALID.replace("Time: 3.035", "Process crashed"), "crash")
        self.reject(VALID.replace("INSTRUMENTATION_RESULT: stream=", "INSTRUMENTATION_RESULT: shortMsg=Process crashed"), "crash")
        self.reject(VALID.replace("INSTRUMENTATION_RESULT: stream=", "INSTRUMENTATION_RESULT: shortMsg=error"), "unexpected instrumentation result")
        self.reject(VALID.replace("INSTRUMENTATION_CODE:", "INSTRUMENTATION_CODES:"), "unknown or malformed")
        self.reject(A_EVENTS + B_EVENTS + terminal() + "FATAL EXCEPTION\n", "after terminal")

    def test_plan_api_23_35_37_expected_catalog(self):
        for api, expected_pass, expected_skip in ((23, 31, 0), (35, 38, 1), (37, 38, 1)):
            with self.subTest(api=api):
                suites = plan(api)
                self.assertEqual([s.name for s in suites], ["sdk", "local", "http", "mobile", "access"])
                self.assertEqual([s.build for s in suites], ["uiTest", "debug", "debug", "debug", "debug"])
                combined = {k: v for suite in suites for k, v in suite.expected.items()}
                self.assertEqual(len(combined), sum(len(s.expected) for s in suites))
                self.assertEqual(list(combined.values()).count(PASS), expected_pass)
                self.assertEqual(list(combined.values()).count(SKIP), expected_skip)
                fallback = HOST + "HttpPlaygroundTest#" + FALLBACK
                self.assertEqual(combined[fallback], PASS if api == 23 else SKIP)
                http = suites[2]
                self.assertEqual(http.selector, fallback if api == 23 else HOST + "HttpPlaygroundTest")
                self.assertEqual(len(http.expected), 1 if api == 23 else 9)

    def test_summary_requires_all_validated_suites(self):
        suites = plan(37)
        transcript = ["\n".join(render(s, s.expected)) for s in suites]
        complete = "\n".join(transcript)
        self.assertEqual(summarize(complete, suites), "Instrumentation total: 38 PASS, 1 SKIP, 0 FAIL")
        for incomplete in (transcript[0], "\n".join(transcript[:-1]),
                           complete + "\n" + transcript[0], complete.replace("SKIP ", "PASS ", 1)):
            with self.subTest(transcript=incomplete[:60]):
                with self.assertRaisesRegex(ValueError, "suite transcript"):
                    summarize(incomplete, suites)

    def test_cli_validates_suite_build_and_emits_reason(self):
        suite = plan(37)[2]
        total = len(suite.expected)
        raw = "".join(start(k, i, total) + end(k, i, -4 if v == SKIP else 0, total)
                      for i, (k, v) in enumerate(suite.expected.items(), 1)) + terminal(total)
        command = [sys.executable, str(Path(__file__).with_name("instrumentation_gate.py")),
                   "check", "--api", "37", "--suite", "http", "--build"]
        success = subprocess.run(command + ["debug"], input=raw, text=True, capture_output=True)
        self.assertEqual(success.returncode, 0, success.stderr)
        self.assertIn("8 PASS, 1 SKIP", success.stdout)
        self.assertIn("API >= 24 debug", success.stdout)
        wrong_build = subprocess.run(command + ["release"], input=raw, text=True, capture_output=True)
        self.assertNotEqual(wrong_build.returncode, 0)
        rejected = subprocess.run(command + ["debug"], input=terminal(total), text=True, capture_output=True)
        self.assertNotEqual(rejected.returncode, 0)


if __name__ == "__main__":
    unittest.main()
