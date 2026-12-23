"""Gets a new version ready: python scripts/release.py 1.1.0

Moves the changelog's unreleased changes under the new version and sets it in the app and the laptop helper.
Once that reaches main, GitHub tests, signs and publishes it. docs/releasing.md has the steps.
"""
import argparse
import re
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = "android/androidApp/build.gradle.kts"
HELPER = "agent/src/usage_widget/__init__.py"
CHANGELOG = "CHANGELOG.md"
PLACES = {APP: r'(?m)^(val appVersion = ")([^"]+)(")', HELPER: r'(?m)^(__version__ = ")([^"]+)(")'}
UNRELEASED = "## Unreleased"


class Problem(Exception):
    pass


def read(root: Path, name: str) -> str:
    return (root / name).read_text(encoding="utf-8")


def versions(root: Path) -> dict[str, str]:
    found = {name: re.search(pattern, read(root, name)) for name, pattern in PLACES.items()}
    if missing := [name for name, match in found.items() if not match]:
        raise Problem(f"no version in {', '.join(missing)}")
    return {name: match[2] for name, match in found.items()}


def current(root: Path) -> str:
    found = versions(root)
    if len(set(found.values())) > 1:
        raise Problem("the versions differ: " + ", ".join(f"{v} in {name}" for name, v in found.items()))
    return found[APP]


def section(text: str, heading: str) -> str | None:
    """What stands under the heading that starts like this, up to the next version. None without that heading."""
    match = re.search(rf"(?ms)^{re.escape(heading)}(?:,[^\n]*)?\n(.*?)(?=^## |\Z)", text)
    return match[1].strip() if match else None


def notes(root: Path) -> str:
    version = current(root)
    found = section(read(root, CHANGELOG), f"## {version}")
    if not found:
        raise Problem(f"{CHANGELOG} says nothing about {version}")
    return found


def number(version: str) -> tuple[int, ...]:
    # Two digits at most, because Android's own version code gives each part two.
    if not re.fullmatch(r"(0|[1-9]\d?)\.(0|[1-9]\d?)\.(0|[1-9]\d?)", version):
        raise Problem(f"{version} is not a version like 1.2.3")
    return tuple(map(int, version.split(".")))


def prepare(root: Path, version: str, today: date) -> None:
    now = current(root)
    if number(version) <= number(now):
        raise Problem(f"{version} is not newer than {now}")
    log = read(root, CHANGELOG)
    if not section(log, UNRELEASED):
        raise Problem(f"nothing under {UNRELEASED} in {CHANGELOG}")
    heading = f"## {version}, {today.day} {today:%B %Y}"
    changed = {CHANGELOG: log.replace(UNRELEASED + "\n", heading + "\n", 1)}
    for name, pattern in PLACES.items():
        changed[name] = re.sub(pattern, rf"\g<1>{version}\g<3>", read(root, name))
    for name, text in changed.items():
        (root / name).write_text(text, encoding="utf-8", newline="\n")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Gets a new version ready to release.")
    what = parser.add_mutually_exclusive_group(required=True)
    what.add_argument("new", nargs="?", help="the new version, such as 1.1.0")
    what.add_argument("--check", action="store_true", help="check that the versions and the changelog agree")
    what.add_argument("--version", action="store_true", help="print the current version")
    what.add_argument("--notes", action="store_true", help="print the current version's part of the changelog")
    args = parser.parse_args(argv)
    try:
        if args.new:
            prepare(ROOT, args.new, date.today())
            print(f"Ready. Look at the changes, commit them as `chore(release): {args.new}` and push to publish.")
        elif args.notes:
            print(notes(ROOT))
        else:
            number(current(ROOT))
            notes(ROOT)
            print(current(ROOT))
    except Problem as problem:
        print(f"release: {problem}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main(sys.argv[1:]))
