"""Tests for coverage_summary.py: python3 -m unittest discover -s scripts"""
import os
import tempfile
import unittest
import xml.etree.ElementTree as ET

import coverage_summary

REPORT = """<report name="app">
  <package name="app/siansa/mix">
    <counter type="INSTRUCTION" missed="5" covered="5"/>
    <counter type="LINE" missed="50" covered="150"/>
  </package>
  <package name="app/siansa/ui">
    <counter type="LINE" missed="700" covered="300"/>
  </package>
  <package name="app/siansa/tiny">
    <counter type="LINE" missed="9" covered="1"/>
  </package>
  <counter type="INSTRUCTION" missed="1" covered="1"/>
  <counter type="LINE" missed="759" covered="451"/>
</report>"""


class CoverageSummaryTest(unittest.TestCase):
    def test_the_total_is_the_reports_own_line_counter(self):
        text = coverage_summary.summary(ET.fromstring(REPORT))
        self.assertIn("**37.3 %**", text)
        self.assertIn("451 of 1,210", text)

    def test_the_least_tested_package_comes_first_and_small_ones_are_left_out(self):
        text = coverage_summary.summary(ET.fromstring(REPORT))
        self.assertLess(text.index("app.siansa.ui"), text.index("app.siansa.mix"))
        self.assertIn("| `app.siansa.ui` | 30.0 % | 1,000 |", text)
        self.assertNotIn("tiny", text)

    def test_a_report_with_no_lines_says_so(self):
        self.assertIn("no lines", coverage_summary.summary(ET.fromstring("<report name='app'/>")))

    def test_no_report_is_said_and_is_no_error(self):
        with tempfile.TemporaryDirectory() as folder:
            self.assertIsNone(coverage_summary.find_report(folder))
            self.assertEqual(0, coverage_summary.main(["coverage_summary.py", folder]))

    def test_the_report_is_found_in_a_folder_below(self):
        with tempfile.TemporaryDirectory() as folder:
            os.makedirs(os.path.join(folder, "test", "debug"))
            path = os.path.join(folder, "test", "debug", "report.xml")
            with open(path, "w") as report:
                report.write(REPORT)
            self.assertEqual(path, coverage_summary.find_report(folder))


if __name__ == "__main__":
    unittest.main()
