import importlib.util
import shutil
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def load(name: str):
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), ROOT / "tools" / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


check_strings = load("check-strings")
release_texts = load("release-texts")


class ReleaseTextsTest(unittest.TestCase):
    """The gate has to fail when one copy of the policy or of the notes is older than its source."""

    def setUp(self) -> None:
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        sources = [*release_texts.POLICY.values(), "NOTICE", "app/build.gradle.kts"]
        sources += [str(p.relative_to(ROOT)) for p in (ROOT / "fastlane/metadata/android").glob("*/changelogs/*.txt")]
        for path in [*sources, *release_texts.generated()]:
            (self.root / path).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(ROOT / path, self.root / path)

    def change(self, path: str, old: str, new: str) -> None:
        file = self.root / path
        text = file.read_text(encoding="utf-8")
        self.assertIn(old, text)
        file.write_text(text.replace(old, new, 1), encoding="utf-8")

    def test_the_project_is_up_to_date(self) -> None:
        self.assertEqual([], check_strings.copy_errors(self.root))

    def test_a_new_changelog_without_new_notes_fails(self) -> None:
        self.change("app/build.gradle.kts", "versionCode = ", "versionCode = 9999")
        errors = check_strings.copy_errors(self.root)
        self.assertEqual(1, len(errors))
        self.assertTrue(errors[0].startswith("fastlane/release-notes.json"))

    def test_each_edited_copy_of_the_policy_fails(self) -> None:
        for path, old in (("PRIVACY.md", "Nothing is collected"), ("docs/zh-Hant/PRIVACY.md", "不收集"), ("docs/quietinbox-privacy.html", "Nothing is collected")):
            before = (self.root / path).read_text(encoding="utf-8")
            self.change(path, old, "x")
            self.assertEqual([path], [e.split(":")[0] for e in check_strings.copy_errors(self.root)])
            (self.root / path).write_text(before, encoding="utf-8")

    def test_a_library_that_is_only_in_the_notice_of_the_repository_fails(self) -> None:
        self.change("NOTICE", "- Dagger and Hilt", "- Dagger and Hilt\n- Another library")
        self.assertEqual(["feature/settings/src/main/res/raw/notice.txt"], [e.split(":")[0] for e in check_strings.copy_errors(self.root)])

    def test_a_point_that_is_missing_in_one_language_fails(self) -> None:
        source = release_texts.POLICY["zh-Hant"]
        self.change(source, "- 你匯出的可閱讀副本", "你匯出的可閱讀副本")
        for path, text in release_texts.generated(self.root).items():
            (self.root / path).write_text(text, encoding="utf-8")
        self.assertEqual(["privacy.md"], [e.split(":")[0] for e in check_strings.copy_errors(self.root)])

    def test_the_policy_names_the_unencrypted_export_and_a_contact(self) -> None:
        for path, words in release_texts.POLICY.items():
            text = (ROOT / words).read_text(encoding="utf-8")
            self.assertRegex(text, r"[\w.]+@[\w.]+", path)
            self.assertIn("INTERNET", text)
        self.assertIn("not encrypted", (ROOT / release_texts.POLICY["en"]).read_text(encoding="utf-8"))
        self.assertIn("沒有加密", (ROOT / release_texts.POLICY["zh-Hant"]).read_text(encoding="utf-8"))

    def test_markup_the_app_would_show_as_it_stands_is_refused(self) -> None:
        with self.assertRaises(SystemExit):
            list(release_texts.blocks("A **bold** word"))


if __name__ == "__main__":
    unittest.main()
