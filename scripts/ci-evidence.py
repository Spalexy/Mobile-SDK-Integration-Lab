"""Write a small, allowlisted summary of Gradle evidence."""
import json
from pathlib import Path
import sys
from xml.etree import ElementTree as ET


def summarize():
    report = {}
    for module in ("feedback-sdk", "host-app"):
        build = Path(module) / "build"
        suites = [
            ET.parse(file).getroot()
            for file in sorted((build / "test-results/testDebugUnitTest").glob("TEST-*.xml"))
        ]
        if not suites or any(suite.tag != "testsuite" for suite in suites):
            raise ValueError(f"Missing or invalid JVM reports for {module}")
        totals = {
            key: sum(int(suite.attrib[key]) for suite in suites)
            for key in ("tests", "failures", "errors", "skipped")
        }
        lint = ET.parse(build / "reports/lint-results-debug.xml").getroot()
        if lint.tag != "issues":
            raise ValueError(f"Unexpected lint report for {module}")
        severities = [issue.attrib["severity"] for issue in lint.findall("issue")]
        lint_errors = sum(severity in ("Error", "Fatal") for severity in severities)
        if totals["tests"] <= 0 or totals["failures"] or totals["errors"] or totals["skipped"] or lint_errors:
            raise ValueError(f"Missing or failed JVM/Lint evidence for {module}")
        report[module] = {
            "jvm": {"PASS": totals["tests"], "FAIL": 0, "SKIP": 0},
            "lint": {"errors": lint_errors, "warnings": severities.count("Warning")},
        }
    return report


if __name__ == "__main__":
    try:
        report = json.dumps(summarize(), indent=2) + "\n"
        (Path(sys.argv[1]) / "quality.json").write_text(report, encoding="utf-8")
        print(report, end="")
    except (OSError, KeyError, ValueError, ET.ParseError) as error:
        sys.exit(f"Evidence validation failed: {type(error).__name__}")
