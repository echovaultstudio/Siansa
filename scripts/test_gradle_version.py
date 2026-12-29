"""The Gradle wrapper (./gradlew, Android Studio) and the workflows must use the same Gradle version."""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


class GradleVersionTest(unittest.TestCase):
    def test_workflows_use_the_wrappers_version(self):
        properties = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8")
        wrapper = re.search(r"gradle-([\d.]+)-bin\.zip", properties).group(1)
        found = [
            (path.name, version)
            for path in sorted((ROOT / ".github/workflows").glob("*.yml"))
            for version in re.findall(r'gradle-version:\s*"?([\w.]+)', path.read_text(encoding="utf-8"))
        ]
        self.assertTrue(found)
        self.assertEqual([], [(name, version) for name, version in found if version != wrapper])


if __name__ == "__main__":
    unittest.main()
