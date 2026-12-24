#!/usr/bin/env python3
"""Writes every copy of a text that has one source.

    python3 tools/release-texts.py                  # after changing the policy, NOTICE or a changelog
    python3 tools/release-texts.py --whatsnew DIR   # the notes as whatsnew-<locale> files, for the Play upload action

The licence page of the app shows NOTICE, from the copy in `feature/settings/src/main/res/raw/notice.txt`.
The privacy policy is `feature/settings/src/main/res/raw*/privacy.md`, the file the app itself shows.
From it come PRIVACY.md, docs/zh-Hant/PRIVACY.md and docs/quietinbox-privacy.html, the page that is
published at pages.stickerstudio.xyz. The release notes are `changelogs/<versionCode>.txt` of each
store language; from them comes fastlane/release-notes.json. `tools/check-strings.py` fails while a
copy differs from its source.
"""
import html
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
POLICY = {"en": "feature/settings/src/main/res/raw/privacy.md", "zh-Hant": "feature/settings/src/main/res/raw-b+zh+Hant/privacy.md"}
MARK = "<!-- Written by tools/release-texts.py. Change {source} instead. -->"
URL = re.compile(r"https://[^\s<（）()，。]+")
MAIL = re.compile(r"[\w.+-]+@[\w-]+\.[\w.]+")

PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Privacy policy - QuietInbox | 隱私權政策 - 靜讀 QuietInbox</title>
    <style>
        body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; line-height: 1.8; color: #223; max-width: 800px; margin: 0 auto; padding: 24px; }}
        h1 {{ border-bottom: 2px solid #1F6F6B; padding-bottom: 10px; color: #1F6F6B; }}
        h2 {{ margin-top: 30px; color: #16514E; }}
        ul {{ padding-left: 20px; }}
        a {{ color: #1F6F6B; }}
        section + section {{ margin-top: 60px; }}
    </style>
</head>
<body>
    {mark}
    <p><a href="#en">English</a> · <a href="#zh-Hant">繁體中文</a></p>
{sections}
</body>
</html>
"""


def blocks(text):
    """The policy uses four things only: a title, headings, paragraphs and lists. Yields (kind, text)."""
    for line in text.splitlines():
        if not line.strip():
            continue
        for kind, start in (("h1", "# "), ("h2", "## "), ("li", "- ")):
            if line.startswith(start):
                yield kind, line[len(start):].strip()
                break
        else:
            if line[0] in "#-*>|` " or "**" in line or "](" in line:
                raise SystemExit(f"privacy.md: the app shows this line as it stands, write it plainly: {line}")
            yield "p", line.strip()


def linked(text):
    text = html.escape(text, quote=False)
    text = URL.sub(lambda m: f'<a href="{m.group(0)}">{m.group(0)}</a>', text)
    return MAIL.sub(lambda m: f'<a href="mailto:{m.group(0)}">{m.group(0)}</a>', text)


def section(language, text):
    out, in_list = [f'    <section id="{language}" lang="{language}">'], False
    for kind, content in blocks(text):
        if (kind == "li") != in_list:
            in_list = kind == "li"
            out.append("    <ul>" if in_list else "    </ul>")
        out.append(f"    {'    ' if in_list else ''}<{kind}>{linked(content)}</{kind}>")
    if in_list:
        out.append("    </ul>")
    return "\n".join([*out, "    </section>"])


def changelogs(root):
    """Store language -> notes of the current version, in the order the folders have. A missing one is check-strings' to report."""
    version = re.search(r"versionCode = (\d+)", (root / "app/build.gradle.kts").read_text()).group(1)
    files = sorted((root / "fastlane/metadata/android").glob(f"*/changelogs/{version}.txt"))
    return {f.parent.parent.name: f.read_text(encoding="utf-8").strip() for f in files}


def generated(root=ROOT):
    """Path -> what it has to contain."""
    policy = {language: (root / path).read_text(encoding="utf-8") for language, path in POLICY.items()}
    notes = [{"language": language, "text": text} for language, text in changelogs(root).items()]
    return {
        "PRIVACY.md": f"{MARK.format(source=POLICY['en'])}\n> 繁體中文：[docs/zh-Hant/PRIVACY.md](docs/zh-Hant/PRIVACY.md)\n\n{policy['en']}",
        "docs/zh-Hant/PRIVACY.md": f"{MARK.format(source=POLICY['zh-Hant'])}\n> English: [../../PRIVACY.md](../../PRIVACY.md)\n\n{policy['zh-Hant']}",
        "docs/quietinbox-privacy.html": PAGE.format(
            mark="<!-- Written by tools/release-texts.py in the QuietInbox project. Change it there. -->",
            sections="\n".join(section(language, text) for language, text in policy.items()),
        ),
        "feature/settings/src/main/res/raw/notice.txt": (root / "NOTICE").read_text(encoding="utf-8"),
        "fastlane/release-notes.json": json.dumps(notes, ensure_ascii=False, indent=2) + "\n",
    }


def main(arguments):
    if arguments[:1] == ["--whatsnew"] and len(arguments) == 2:
        directory = Path(arguments[1])
        directory.mkdir(parents=True, exist_ok=True)
        for language, text in changelogs(ROOT).items():
            (directory / f"whatsnew-{language}").write_text(text + "\n", encoding="utf-8")
        return 0
    if arguments:
        print(__doc__)
        return 2
    for path, text in generated().items():
        (ROOT / path).write_text(text, encoding="utf-8")
        print(path)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
