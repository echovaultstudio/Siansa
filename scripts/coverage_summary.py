"""The unit tests' coverage in words (issue #1970): the share of the app's lines they reach, and the least tested
packages, from the JaCoCo report Gradle writes (:app:createDebugUnitTestCoverageReport -Pcoverage).

    python3 scripts/coverage_summary.py app/build/reports/coverage

Prints Markdown for a workflow run's summary. No report found is said, not an error: the tests failed before it.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

# A package with fewer lines than this says little either way, so it isn't listed among the least tested.
SMALL = 100
LISTED = 12


def lines(element):
    """(reached, all) lines of a report's element, from its own LINE counter."""
    for counter in element.findall("counter"):
        if counter.get("type") == "LINE":
            covered, missed = int(counter.get("covered")), int(counter.get("missed"))
            return covered, covered + missed
    return 0, 0


def percent(covered, total):
    return f"{100 * covered / total:.1f} %" if total else "no lines"


def summary(root):
    """The report as Markdown: the total, then the least tested packages of some size."""
    covered, total = lines(root)
    reached = f"**{percent(covered, total)}** of the app's lines are reached by the unit tests ({covered:,} of {total:,})."
    out = ["### Unit test coverage", "", reached, ""]
    packages = []
    for package in root.findall("package"):
        c, t = lines(package)
        if t >= SMALL:
            packages.append((c / t, package.get("name").replace("/", "."), c, t))
    if packages:
        out += ["Least tested packages:", "", "| Package | Reached | Lines |", "|---|---|---|"]
        out += [f"| `{name}` | {percent(c, t)} | {t:,} |" for _, name, c, t in sorted(packages)[:LISTED]]
    return "\n".join(out)


def find_report(folder):
    reports = sorted(glob.glob(os.path.join(folder, "**", "*.xml"), recursive=True))
    return reports[0] if reports else None


def main(argv):
    report = find_report(argv[1] if len(argv) > 1 else "app/build/reports/coverage")
    if report is None:
        print("### Unit test coverage\n\nNo report: the tests didn't finish.")
        return 0
    print(summary(ET.parse(report).getroot()))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
