#!/usr/bin/env python3
"""Language gate. For every module, the translated `values-*` directories must carry exactly the string
and plurals names of the default `values` directory (all resource XML files of a directory are merged),
with the same format placeholders, and every plurals must have exactly the CLDR categories its language
uses. Labels in tight places (bottom bar, tabs, chips) have a length limit. The languages must be the
same everywhere: each module's catalogues, `AppLanguage.CHOICES`, `locales_config.xml` and
`localeFilters`, and the bundle must not split them. Store texts under fastlane/ must exist for each of them and fit Google Play's limits.
The copies that `tools/release-texts.py` writes (privacy policy, release notes) must match their source.

The owner's GitHub accounts 404. Catalogues must not name github.com/aa22396584 or github.com/ImL1s,
and `about_source` (when present) must name the canonical GitLab project.

    python3 tools/check-strings.py            # all modules with a res/values/strings.xml
    python3 tools/check-strings.py --locales  # also print the locale set per module

Exit 1 on any mismatch. Identical (untranslated) values are reported as warnings, not failures,
because a few strings (app name, file-name pattern, weekday abbreviations) are legitimately shared.
"""
import importlib.util
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PLACEHOLDER = re.compile(r"%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdf]|%%")
# values-ja, values-ko, values-zh-rTW, values-b+zh+Hant …; never values-night / values-v31 / values-sw600dp.
LOCALE_DIR = re.compile(r"values-(?!(?:tv|car|desk|watch|vrheadset|night|land|port)$)(b\+[A-Za-z0-9+]+|[a-z]{2,3}(-r[A-Z]{2})?)")
SHARED_OK = {"app_name", "backup_file_name", "analytics_share", "analytics_range_line", "analytics_emoji_title"}
# CLDR 47 cardinal categories. "many" of Spanish, French and Portuguese is for millions (1 000 000 de ...).
PLURALS = {
    "en": {"one", "other"}, "de": {"one", "other"}, "hi": {"one", "other"},
    "es": {"one", "many", "other"}, "fr": {"one", "many", "other"}, "pt": {"one", "many", "other"},
    "ru": {"one", "few", "many", "other"}, "ar": {"zero", "one", "two", "few", "many", "other"},
    "in": {"other"}, "vi": {"other"}, "th": {"other"}, "zh": {"other"}, "ja": {"other"}, "ko": {"other"},
}
# In Arabic these three name the number in words ("two messages" is one word), so it may be left out.
NUMBER_IN_WORDS = {("ar", "zero"), ("ar", "one"), ("ar", "two")}
# Longest label that still fits its place; measured on a 360 dp screen (see docs/LANGUAGES.md).
MAX_LENGTH = [(re.compile(p), n) for p, n in (
    (r"nav_.*", 16), (r"action_.*", 24), (r"analytics_tab_.*", 18), (r"search_range_.*", 18), (r"theme_(system|light|dark)", 12),
    (r"inbox_filter_.*", 16), (r"ob_(next|back|finish|skip)", 16),
)]
STORE_LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
CHANGELOG_LIMIT = 500
# fastlane directory of each offered language (BCP 47 tag -> Play listing language).
STORE = {
    "en": "en-US", "id": "id", "de": "de-DE", "es": "es-ES", "fr": "fr-FR", "pt-BR": "pt-BR", "vi": "vi", "ru": "ru-RU",
    "ar": "ar", "hi": "hi-IN", "th": "th", "zh-Hant": "zh-TW", "zh-Hans": "zh-CN", "ja": "ja-JP", "ko": "ko-KR",
}
DEAD_OWNER_GITHUB = re.compile(r"github\.com/(?:aa22396584|ImL1s)\b", re.I)
CANONICAL_PROJECT = "gitlab.com/aa22396584/quietinbox"


def catalogue(directory: Path):
    """Merges every resource XML file of one values directory."""
    strings, plurals = {}, {}
    for path in sorted(directory.glob("*.xml")):
        root = ET.parse(path).getroot()
        if root.tag != "resources":
            continue
        for el in root:
            if el.get("translatable") == "false":
                continue
            if el.tag == "string":
                strings[el.get("name")] = el.text or ""
            elif el.tag == "plurals":
                plurals[el.get("name")] = {i.get("quantity"): (i.text or "") for i in el.findall("item")}
    return strings, plurals


def placeholders(text: str):
    return sorted(m.group(0) for m in PLACEHOLDER.finditer(text))


def catalogue_texts(strings, plurals):
    """Yields (name, text) for every translatable value in one catalogue."""
    for name, text in strings.items():
        yield name, text
    for name, items in plurals.items():
        for quantity, text in items.items():
            yield f"{name}/{quantity}", text


def owner_github_errors(rel, strings, plurals):
    errors = []
    for name, text in catalogue_texts(strings, plurals):
        if DEAD_OWNER_GITHUB.search(text):
            errors.append(
                f"{rel}: {name} still names github.com/aa22396584 or github.com/ImL1s"
            )
    if "about_source" in strings and CANONICAL_PROJECT not in strings["about_source"]:
        errors.append(f"{rel}: about_source must name {CANONICAL_PROJECT}")
    return errors


def tag_of(directory: str) -> str:
    """values-in -> id, values-pt-rBR -> pt-BR, values-b+zh+Hant -> zh-Hant."""
    name = directory.removeprefix("values-")
    if name.startswith("b+"):
        return "-".join(name[2:].split("+"))
    return "id" if name == "in" else name.replace("-r", "-")


def language_errors(modules):
    """Every place that lists languages must list the same ones."""
    errors = []
    source = (ROOT / "platform/storage/src/main/kotlin/dev/quietinbox/platform/storage/settings/AppLanguage.kt").read_text()
    offered = set(re.findall(r'Choice\("([^"]+)", "', source))
    listed = {el.get("{http://schemas.android.com/apk/res/android}name") for el in ET.parse(ROOT / "app/src/main/res/xml/locales_config.xml").getroot()}
    filters = re.search(r"localeFilters \+= listOf\(([^)]*)\)", (ROOT / "app/build.gradle.kts").read_text()).group(1)
    # The regional Chinese folders are there for library strings, which know no script folders.
    packaged = {tag_of("values-" + f) for f in re.findall(r'"([^"]+)"', filters)} - {"zh-TW", "zh-CN", "zh-HK"}
    places = {"AppLanguage.CHOICES": offered, "locales_config.xml": listed, "localeFilters": packaged}
    places.update({f"{m} catalogues": tags | {"en"} for m, tags in modules.items()})
    for place, tags in places.items():
        if tags != offered:
            errors.append(f"{place}: missing {sorted(offered - tags)}, not offered in the app {sorted(tags - offered)}")
    return errors, offered


def bundle_errors():
    """Google Play would leave the languages out that the phone is not set to; the picker offers them all."""
    build = (ROOT / "app/build.gradle.kts").read_text()
    if not re.search(r"bundle\s*\{(?:[^{}]|\{[^{}]*\})*language\s*\{\s*enableSplit\s*=\s*false\s*\}", build):
        return ["app/build.gradle.kts: bundle { language { enableSplit = false } } is missing"]
    return []


def store_errors(offered):
    errors = []
    version = re.search(r"versionCode = (\d+)", (ROOT / "app/build.gradle.kts").read_text()).group(1)
    for tag in sorted(offered):
        directory = ROOT / "fastlane/metadata/android" / STORE.get(tag, "?")
        files = {name: (directory / name, limit) for name, limit in STORE_LIMITS.items()}
        files["changelog"] = (directory / "changelogs" / f"{version}.txt", CHANGELOG_LIMIT)
        for path, limit in files.values():
            if not path.is_file():
                errors.append(f"{path.relative_to(ROOT)}: missing")
                continue
            length = len(path.read_text(encoding="utf-8").strip())
            if not 0 < length <= limit:
                errors.append(f"{path.relative_to(ROOT)}: {length} characters, allowed 1 to {limit}")
    return errors


def copy_errors(root=ROOT):
    """The policy in the app, on the web and in the project is one text, and the notes for Google Play are this version's."""
    spec = importlib.util.spec_from_file_location("release_texts", Path(__file__).resolve().parent / "release-texts.py")
    release_texts = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(release_texts)
    errors = []
    for path, text in release_texts.generated(root).items():
        file = root / path
        if not file.is_file() or file.read_text(encoding="utf-8") != text:
            errors.append(f"{path}: differs from its source, run python3 tools/release-texts.py")
    english, chinese = ([kind for kind, _ in release_texts.blocks((root / p).read_text(encoding="utf-8"))] for p in release_texts.POLICY.values())
    if english != chinese:
        errors.append("privacy.md: the English and the Chinese text do not have the same headings, paragraphs and list items")
    return errors


def main() -> int:
    show = "--locales" in sys.argv
    failures, warnings = [], []
    modules = {}
    base_dirs = sorted(set(ROOT.glob("*/src/main/res/values")) | set(ROOT.glob("*/*/src/main/res/values")))
    for base_dir in base_dirs:
        module = base_dir.parents[3]
        base_s, base_p = catalogue(base_dir)
        if not base_s and not base_p:
            continue
        failures.extend(owner_github_errors(base_dir.relative_to(ROOT), base_s, base_p))
        # Only locale-qualified directories are catalogues; values-night / values-v31 restyle, they do not translate.
        locales = sorted(d for d in base_dir.parent.glob("values-*") if LOCALE_DIR.fullmatch(d.name) and any(catalogue(d)))
        modules[module.relative_to(ROOT)] = {tag_of(d.name) for d in locales}
        if show:
            print(f"{module.relative_to(ROOT)}: {[d.name for d in locales]}")
        for loc in locales:
            rel = loc.relative_to(ROOT)
            s, p = catalogue(loc)
            failures.extend(owner_github_errors(rel, s, p))
            for missing in sorted(set(base_s) - set(s)):
                failures.append(f"{rel}: missing string {missing}")
            for extra in sorted(set(s) - set(base_s)):
                failures.append(f"{rel}: unknown string {extra}")
            for name in sorted(set(base_s) & set(s)):
                if placeholders(base_s[name]) != placeholders(s[name]):
                    failures.append(f"{rel}: placeholders differ for {name}: {placeholders(base_s[name])} vs {placeholders(s[name])}")
                for pattern, limit in MAX_LENGTH:
                    if pattern.fullmatch(name) and len(s[name].replace("\\'", "'")) > limit:
                        failures.append(f"{rel}: {name} has {len(s[name])} characters, its place allows {limit}: {s[name]}")
                # One or two words may really be the same ("Emojis", "Conversation"); a sentence may not.
                if s[name] == base_s[name] and name not in SHARED_OK and len(re.findall(r"[A-Za-z]{3,}", base_s[name])) >= 3:
                    warnings.append(f"{rel}: {name} is identical to the default catalogue")
            for missing in sorted(set(base_p) - set(p)):
                failures.append(f"{rel}: missing plurals {missing}")
            for extra in sorted(set(p) - set(base_p)):
                failures.append(f"{rel}: unknown plurals {extra}")
            language = re.split(r"[-+]", loc.name.removeprefix("values-").removeprefix("b+"))[0]
            for name, items in p.items():
                if language not in PLURALS:
                    failures.append(f"{rel}: add the plural categories of `{language}` to PLURALS")
                    break
                if set(items) != PLURALS[language]:
                    failures.append(f"{rel}: plurals {name} has {sorted(items)}, the language uses {sorted(PLURALS[language])}")
                for q, text in items.items():
                    expected = placeholders(base_p.get(name, {}).get("other", ""))
                    if (language, q) in NUMBER_IN_WORDS and placeholders(text) == [x for x in expected if x != "%1$d"]:
                        continue
                    if placeholders(text) != expected:
                        failures.append(f"{rel}: placeholders differ for plurals {name}/{q}")
    errors, offered = language_errors(modules)
    failures.extend(errors)
    failures.extend(bundle_errors())
    failures.extend(store_errors(offered))
    failures.extend(copy_errors())
    for w in warnings:
        print(f"warning: {w}")
    for e in failures:
        print(f"error: {e}")
    print(f"{'FAIL' if failures else 'OK'}: {len(failures)} error(s), {len(warnings)} warning(s)")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
