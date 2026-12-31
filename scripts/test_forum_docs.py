"""The guides in docs/, as the forum shows them (docs/forum.json): every page is listed, links between pages lead
somewhere, and none is longer than a forum post can be."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LONGEST = 32000  # characters in a forum post


def anchors(text):
    """A page's headings as GitHub names them in an address."""
    heads = re.findall(r"^#+ (.*)", re.sub(r"^```.*?^```", "", text, flags=re.S | re.M), re.M)
    names = [re.sub(r"[^\w\- ]", "", re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", h).lower()).replace(" ", "-") for h in heads]
    return {n if (before := names[:i].count(n)) == 0 else f"{n}-{before}" for i, n in enumerate(names)}


class ForumDocsTest(unittest.TestCase):
    def setUp(self):
        self.forum = json.loads((ROOT / "docs/forum.json").read_text())
        self.pages = [p for s in self.forum["sections"] for p in s["pages"]]
        self.files = [p["file"] for p in self.pages] + self.forum["shown_with_beats"]

    def test_every_page_is_listed_once(self):
        listed = self.files + self.forum["not_published"]
        self.assertEqual(sorted(set(listed)), sorted(listed))
        there = {str(f.relative_to(ROOT)) for f in (ROOT / "docs").rglob("*.md")}
        self.assertEqual(there, set(listed), "list every page in docs/forum.json")

    def test_the_menu_is_whole(self):
        ids = [p["id"] for p in self.pages]
        self.assertEqual(sorted(set(ids)), sorted(ids))
        for p in self.pages:
            self.assertRegex(p["id"], r"^[a-z]+(-[a-z]+)*$")
            # siansa.app/docs/beats… are the pages of Siansa Beats, listed in its own repository.
            self.assertFalse(p["id"].startswith("beats"), p["id"])
            self.assertTrue(p["title"] and p["short"], p["id"])

    def test_no_page_is_longer_than_a_forum_post(self):
        for f in self.files:
            self.assertLess(len((ROOT / f).read_text()), LONGEST, f"{f}: split it")

    def test_only_what_the_forum_copy_understands(self):
        for f in self.files:
            text = (ROOT / f).read_text()
            self.assertNotRegex(text, r"(?m)^\s*(````|~~~)", f"{f}: a block of code is between lines of three backticks")
            self.assertNotRegex(text, r"\]\([^)\s]+\s+[\"'(]", f"{f}: a link has no title of its own")

    def test_links_between_pages_lead_somewhere(self):
        for f in self.files + ["docs/README.md", "docs/MAINTAINING.md"]:
            text = (ROOT / f).read_text()
            for target, anchor in re.findall(r"\]\((?!https?:|mailto:)([^)#\s]*)#?([^)\s]*)\)", text):
                to = (ROOT / f).parent / target if target else ROOT / f
                self.assertTrue(to.exists(), f"{f}: {target}")
                if anchor and to.suffix == ".md":
                    self.assertIn(anchor, anchors(to.read_text()), f"{f}: {target}#{anchor}")


if __name__ == "__main__":
    unittest.main()
