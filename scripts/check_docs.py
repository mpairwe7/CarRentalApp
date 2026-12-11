#!/usr/bin/env python3
"""Fails when the docs point at something that isn't there.

    python3 scripts/check_docs.py              check this repository
    python3 scripts/check_docs.py --self-test  prove that the checks can fail
"""
import re
import sys
import tempfile
from pathlib import Path

SKIP_DIRS = {".git", ".gradle", ".kotlin", ".audit", "build", "node_modules"}
REPO_DIRS = ("app/", "shared/", "server/", "docs/", "scripts/", "gradle/", ".github/")
ADR_SECTIONS = ("Context and Problem Statement", "Considered Options", "Decision Outcome", "Consequences", "Confirmation")
ADR_STATUSES = ("proposed", "accepted", "rejected", "deprecated", "superseded")

FENCE = re.compile(r"[ \t]*(`{3,}|~{3,})(.*)")
LINK = re.compile(r"\[[^\]]*\]\(([^)\s]+)\)")
CODE = re.compile(r"`([^`\n]+)`")
TEST = re.compile(r"`(\w+Test)::([^`\n]+)`")
ADR_ID = re.compile(r"\bADR-(\d{4})\b")
ADR_FILE = re.compile(r"ADR-(\d{4})-[a-z0-9-]+\.md")


def outside_fences(text):
    """The text with fenced code blocks removed. A block ends at a fence of the same character, at least as long.
    A line that starts with backticks and has another backtick after them is inline code, not a fence."""
    kept, opened = [], None
    for line in text.split("\n"):
        fence = FENCE.fullmatch(line)
        if fence and fence.group(1)[0] == "`" and "`" in fence.group(2):
            fence = None
        if opened is None and fence:
            opened = fence.group(1)
        elif opened is None:
            kept.append(line)
        elif fence and fence.group(1)[0] == opened[0] and len(fence.group(1)) >= len(opened) and not fence.group(2).strip():
            opened = None
    return "\n".join(kept)


def files(root, pattern):
    return sorted(p for p in root.rglob(pattern) if not SKIP_DIRS & set(p.relative_to(root).parts))


def check(root):
    problems = []
    adrs = {m.group(1): p for p in files(root, "ADR-*.md") if (m := ADR_FILE.fullmatch(p.name))}
    tests = 0

    for page in files(root, "*.md"):
        where = page.relative_to(root)
        text = outside_fences(page.read_text(encoding="utf-8"))

        # shortcut: the part of a link after "#" is not checked, add a heading check if broken anchors show up.
        for target in LINK.findall(text):
            path = target.split("#")[0]
            if path and not re.match(r"[a-z]+:", path) and not (page.parent / path).exists():
                problems.append(f"{where}: the link to {target} points at nothing")

        for span in CODE.findall(text):
            is_path = span.startswith(REPO_DIRS) and not re.search(r"[\s*<]|\.\.\.|/build/", span)
            if is_path and not (root / span).exists():
                problems.append(f"{where}: `{span}` doesn't exist")

        for number in ADR_ID.findall(text):
            if number not in adrs:
                problems.append(f"{where}: ADR-{number} doesn't exist")

        for class_name, test_name in TEST.findall(text):
            tests += 1
            sources = files(root, f"{class_name}.kt")
            declared = re.compile(r"fun\s+(`" + re.escape(test_name) + r"`|" + re.escape(test_name) + r"\s*\()")
            if not any(declared.search(source.read_text(encoding="utf-8")) for source in sources):
                problems.append(f"{where}: no test named '{test_name}' in {class_name}")

    index = root / "docs/adr/README.md"
    index_rows = index.read_text(encoding="utf-8").splitlines() if index.exists() else []
    for page in files(root, "ADR-*.md"):
        where = page.relative_to(root)
        number = ADR_FILE.fullmatch(page.name)
        text = page.read_text(encoding="utf-8")
        front_matter = re.match(r"---\n(.*?\n)---\n", text, re.S)
        fields = dict(re.findall(r"^(\w+): *(.*?) *$", front_matter.group(1), re.M)) if front_matter else {}
        status = fields.get("status", "")
        if not number:
            problems.append(f"{where}: name the file ADR-NNNN-lower-case-words.md")
            continue
        if not status.startswith(ADR_STATUSES):
            problems.append(f"{where}: the front matter needs a status, one of {', '.join(ADR_STATUSES)}")
            status = ""
        if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", fields.get("date", "")):
            problems.append(f"{where}: the front matter needs a date as YYYY-MM-DD")
        if not re.search(rf"^# ADR-{number.group(1)}: \S", text, re.M):
            problems.append(f"{where}: the title must start with '# ADR-{number.group(1)}: '")
        for section in ADR_SECTIONS:
            if not re.search(rf"^###? {section}$", text, re.M):
                problems.append(f"{where}: the section '{section}' is missing")
        row = next((line for line in index_rows if f"({page.name})" in line), None)
        if row is None:
            problems.append(f"{where}: not listed in docs/adr/README.md")
        elif status and row.strip().strip("|").split("|")[-1].strip().lower() != status.lower():
            problems.append(f"docs/adr/README.md: the status of {page.name} should be '{status}'")

    summary = f"{len(files(root, '*.md'))} Markdown files, {len(adrs)} decision records, {tests} test pointers"
    return list(dict.fromkeys(problems)), summary


def self_test():
    """Builds a small repository with one break of each kind, and checks that each one is reported."""
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        (root / "docs/adr").mkdir(parents=True)
        (root / "app").mkdir()
        good_adr = (
            "---\nstatus: accepted\ndate: 2026-12-10\n---\n\n# ADR-0001: A title\n\n"
            "## Context and Problem Statement\n\n## Considered Options\n\n## Decision Outcome\n\n### Consequences\n\n"
            "## Confirmation\n"
        )
        (root / "docs/adr/ADR-0001-good.md").write_text(good_adr)
        (root / "docs/adr/README.md").write_text("| [ADR-0001](ADR-0001-good.md) | A title | Accepted |\n")
        (root / "app/FooTest.kt").write_text("@Test fun `books a car`() {}\n@Test fun plainName() {}\n")
        (root / "docs/ok.md").write_text(
            "[index](adr/README.md) `app/FooTest.kt` `FooTest::books a car` `FooTest::plainName` ADR-0001\n"
            "```\n[ignored](nowhere.md) `app/Ignored.kt`\n```\n"
            "````markdown\n```\n[ignored](inside-a-longer-fence.md)\n```\n````\n"
        )
        problems, _ = check(root)
        assert not problems, problems

        (root / "docs/broken.md").write_text(
            "[gone](gone.md) `app/Gone.kt` `FooTest::no such test` ADR-0007\n"
        )
        (root / "docs/inline.md").write_text("```inline code``` opens no fence\n[after](after-inline-code.md)\n")
        (root / "docs/adr/ADR-0002-bad.md").write_text(good_adr.replace("0001", "0002").replace("## Confirmation\n", ""))
        (root / "docs/adr/ADR-0003-drifted.md").write_text(good_adr.replace("0001", "0003").replace("accepted", "proposed"))
        (root / "docs/adr/ADR-0004-reuse-accepted-bookings.md").write_text(good_adr.replace("0001", "0004"))
        (root / "docs/adr/ADR-0005-status-in-body.md").write_text(
            good_adr.replace("0001", "0005").replace("status: accepted\n", "") + "\nstatus: accepted\n\n---\n"
        )
        (root / "docs/adr/ADR-0006-no-options.md").write_text(
            good_adr.replace("0001", "0006").replace("## Considered Options\n\n", "")
        )
        with (root / "docs/adr/README.md").open("a") as index:
            index.write("| [ADR-0003](ADR-0003-drifted.md) | A title | Accepted |\n")
            index.write("| [ADR-0004](ADR-0004-reuse-accepted-bookings.md) | A title | Proposed |\n")
            index.write("| [ADR-0005](ADR-0005-status-in-body.md) | A title | Accepted |\n")
            index.write("| [ADR-0006](ADR-0006-no-options.md) | A title | Accepted |\n")
        problems, _ = check(root)
        for expected in (
            "the link to gone.md points at nothing",
            "`app/Gone.kt` doesn't exist",
            "no test named 'no such test' in FooTest",
            "ADR-0007 doesn't exist",
            "ADR-0002-bad.md: the section 'Confirmation' is missing",
            "ADR-0002-bad.md: not listed in docs/adr/README.md",
            "the status of ADR-0003-drifted.md should be 'proposed'",
            "the status of ADR-0004-reuse-accepted-bookings.md should be 'accepted'",
            "ADR-0005-status-in-body.md: the front matter needs a status",
            "ADR-0006-no-options.md: the section 'Considered Options' is missing",
            "docs/inline.md: the link to after-inline-code.md points at nothing",
        ):
            assert any(expected in problem for problem in problems), f"not reported: {expected}\n{problems}"
        assert len(problems) == 11, problems
    print("self-test: each kind of break is reported")


if __name__ == "__main__":
    if "--self-test" in sys.argv:
        self_test()
        sys.exit(0)
    found, checked = check(Path(__file__).resolve().parent.parent)
    for problem in found:
        print(problem)
    print(f"{'FAILED' if found else 'OK'}: {checked}" + (f", {len(found)} to fix" if found else ""))
    sys.exit(1 if found else 0)
