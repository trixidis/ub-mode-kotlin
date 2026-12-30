"""The Kotlin code a diff touches, so that a gate judges the change and not the whole app.

    python3 touched.py [BASE]    list the touched files; exit 1 when there is none

BASE is a commit; the diff runs from where HEAD left it to the files on disk,
committed or not, untracked files included. Without BASE: the main branch.
"""
import importlib.machinery
import importlib.util
import re
import subprocess
import sys
from argparse import Namespace
from pathlib import Path

sys.dont_write_bytecode = True

EMPTY_TREE = "4b825dc642cb6eb9a060e54bf8d69288fbee4904"
MAIN_BRANCHES = ["origin/HEAD", "origin/main", "origin/master", "main", "master"]
HUNK = re.compile(r"^@@ -\d+(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")
PACKAGE = re.compile(r"^\s*package\s+([\w.`]+)", re.MULTILINE)


def sibling(name):
    """Import a neighbouring script; they carry no .py extension."""
    path = str(Path(__file__).resolve().parent / name)
    loader = importlib.machinery.SourceFileLoader(name, path)
    module = importlib.util.module_from_spec(importlib.util.spec_from_loader(name, loader))
    sys.modules[name] = module
    loader.exec_module(module)
    return module


def git(*args, check=True):
    run = subprocess.run(["git", "-c", "core.quotepath=off", *args], stdout=subprocess.PIPE,
                         stderr=subprocess.PIPE, encoding="utf-8", errors="replace")
    if run.returncode and check:
        raise SystemExit(f"git {args[0]}: {run.stderr.strip()}")
    return run.stdout if not run.returncode else ""


def fork_point(base=None):
    """The commit the change started from."""
    if not git("rev-parse", "--verify", "-q", "HEAD", check=False):
        return EMPTY_TREE
    if base == EMPTY_TREE:
        return base
    if base:
        git("rev-parse", "--verify", f"{base}^{{commit}}")
    for candidate in [base] if base else MAIN_BRANCHES:
        found = git("merge-base", candidate, "HEAD", check=False).strip()
        if found:
            return found
    return base or "HEAD"


class Touched:
    def __init__(self, base=None):
        self.root = Path(git("rev-parse", "--show-toplevel").strip()).resolve()
        self.base = fork_point(base)
        self.lines = {}   # path -> added or rewritten lines
        self.cuts = {}    # path -> lines after which something was deleted
        self._functions = {}
        self._read_diff()
        for name in git("ls-files", "-z", "-o", "--exclude-standard", "--full-name",
                        "--", ":(top)*.kt", ":(top)*.kts").split("\0"):
            if name:
                path = self.root / name
                self.lines[path] = set(range(1, len(self._text(path).splitlines()) + 1))

    def _read_diff(self):
        rows = iter(git("diff", "-U0", "-M", "--no-color", "--no-ext-diff", "--src-prefix=a/", "--dst-prefix=b/",
                        self.base, "--", ":(top)*.kt", ":(top)*.kts").split("\n"))
        path = None
        for row in rows:
            hunk = HUNK.match(row)
            if row.startswith("+++ "):
                name = row[4:].rstrip("\t")
                path = None if name == "/dev/null" else self.root / name[2:]
            elif hunk:
                removed, start, added = int(hunk[1] or 1), int(hunk[2]), int(hunk[3] or 1)
                for _ in range(removed + added):   # the code itself may look like a header
                    next(rows, None)
                if path and added:
                    self.lines.setdefault(path, set()).update(range(start, start + added))
                elif path:
                    self.cuts.setdefault(path, set()).add(start)

    @staticmethod
    def _text(path):
        return path.read_text(encoding="utf-8", errors="replace")

    @property
    def files(self):
        return sorted(self.lines.keys() | self.cuts.keys())

    def functions(self, path):
        """Touched functions of a file, as (name, first line, last line)."""
        path = Path(path).resolve()
        if path not in self._functions:
            self._functions[path] = []
            if path in self.lines or path in self.cuts:
                units = sibling("dry").units_of(path, self._text(path), Namespace(min_lines=1, k=1))
                spans = [(u.function, u.line, u.line + u.lines - 1) for u in units]
                self._functions[path] = [s for s in spans if self._changed(path, s[1], s[2])]
        return self._functions[path]

    def _changed(self, path, first, last):
        return (any(first <= n <= last for n in self.lines.get(path, ()))
                or any(first <= n < last for n in self.cuts.get(path, ())))

    def line(self, path, first, last=None):
        """Was one of these lines written by the change?"""
        lines = self.lines.get(Path(path).resolve(), ())
        return any(first <= n <= (last or first) for n in lines)

    def in_function(self, path, line):
        return self.line(path, line) or any(a <= line <= b for _, a, b in self.functions(path))

    def declares(self, path, line):
        """Is this the first line of a touched function? Findings about a whole function sit there."""
        return any(a == line for _, a, _ in self.functions(path))

    def compiled(self, qualified_class, source):
        """Touched files a class of a bytecode report can come from: same name, same package."""
        package = qualified_class.replace("/", ".").rpartition(".")[0]
        for path in self.files:
            if path.name == source and path.is_file():
                found = PACKAGE.search(self._text(path))
                if (found[1].replace("`", "") if found else "") == package:
                    yield path


def add_option(parser):
    parser.add_argument("--diff", metavar="BASE", nargs="?", const="",
                        help="judge only the code changed since BASE (default: the main branch)")


def from_option(value):
    return None if value is None else Touched(value or None)


if __name__ == "__main__":
    touched = Touched((sys.argv[1:] or [None])[0] or None)
    for file in touched.files:
        print(file.relative_to(touched.root))
    sys.exit(0 if touched.files else 1)
