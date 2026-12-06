#!/usr/bin/env python3
"""Fails if the repo would publish game data, built binaries, internal notes or personal data.

Usage: python scripts/publish_check.py [--base origin/main]
Checks every tracked file (names and text) and the author/committer of every commit after --base.
"""
import argparse, re, subprocess, sys

BINARY_EXT = re.compile(r"\.(xex|iso|god|stfs|shaderpack|apk|aab|so|dll|exe|xpr|xmv|wmv|bik|pak|arc|ar)$", re.I)
GAME_DIRS = re.compile(r"^(generated[^/]*|gamedata|updatedata|assets|TopSpin4_TU1|cache|out)/", re.I)
INTERNAL = re.compile(r"(^|/)(HANDOFF\.md|PROMPT-[^/]*|AGENTS\.local\.md)$|^docs/(contratos|fichas)/|^\.claude/worktrees/", re.I)
PERSONAL = re.compile(r"[Uu]sers[/\\]+juanm|juanmat97@gmail|juanm@MATEO|R5CX41062QJ|ce091829d862a73a01|Documents[/\\]+Projects|E:[/\\]+Archivo|E:[/\\]+MULTIMEDIA")


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, encoding="utf-8", errors="replace", check=True).stdout


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="origin/main")
    base = ap.parse_args().base
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    problems = []
    for path in git("ls-files").splitlines():
        if path == "scripts/publish_check.py":
            continue
        if BINARY_EXT.search(path) or GAME_DIRS.search(path):
            problems.append(f"game data or binary: {path}")
        if INTERNAL.search(path):
            problems.append(f"internal file: {path}")
        if PERSONAL.search(path):
            problems.append(f"personal path in name: {path}")
        try:
            with open(path, encoding="utf-8", errors="strict") as f:
                for n, line in enumerate(f, 1):
                    if PERSONAL.search(line):
                        problems.append(f"personal data: {path}:{n}: {line.strip()[:120]}")
        except (UnicodeDecodeError, IsADirectoryError, FileNotFoundError):
            pass
    for line in git("log", "--format=%h %ae %ce %s", f"{base}..HEAD").splitlines():
        if PERSONAL.search(line):
            problems.append(f"personal data in commit: {line[:120]}")
    for p in problems:
        print(p)
    print(f"publish_check: {len(problems)} problem(s)")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
