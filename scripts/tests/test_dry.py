"""Behaviour tests for scripts/dry."""
import json
import subprocess
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
DRY = HERE.parent / "dry"
TREE = HERE / "fixtures" / "dry"


def run(*args):
    proc = subprocess.run([sys.executable, str(DRY), *map(str, args)], capture_output=True, text=True)
    return proc.returncode, proc.stdout, proc.stderr


def pairs(*args):
    code, out, err = run("--json", *args)
    assert out, err
    return code, {frozenset((p["a"]["function"], p["b"]["function"])): p for p in json.loads(out)["pairs"]}


class Dry(unittest.TestCase):
    def test_renamed_locals_and_literals_are_still_duplicates(self):
        _, found = pairs(TREE / "src/main")
        self.assertEqual(found[frozenset({"alpha", "beta"})]["score"], 1.0)

    def test_gate_fails_and_points_at_both_functions(self):
        code, out, _ = run(TREE / "src/main")
        self.assertEqual(code, 1)
        self.assertIn("Odd.kt:4", out)
        self.assertIn("Even.kt:3", out)

    def test_different_structure_is_not_reported(self):
        _, found = pairs(TREE / "src/main")
        self.assertEqual(set(found), {frozenset({"alpha", "beta"})})

    def test_methods_inside_classes_are_units_too(self):
        _, found = pairs("--threshold", "0", TREE / "src/main")
        self.assertIn(frozenset({"Garage.park", "unrelated"}), found)

    def test_functions_shorter_than_min_lines_are_ignored(self):
        _, found = pairs("--threshold", "0", TREE / "src/main")
        self.assertFalse(any("tiny" in pair for pair in found))

    def test_test_source_sets_are_skipped_by_default(self):
        _, found = pairs(TREE)
        self.assertEqual(len(found), 1)

    def test_test_source_sets_can_be_included(self):
        _, found = pairs("--include-tests", TREE)
        self.assertGreater(len(found), 1)

    def test_clean_tree_passes(self):
        code, out, _ = run("--threshold", "1.01", TREE / "src/main")
        self.assertEqual(code, 0)
        self.assertIn("dry: OK", out)


if __name__ == "__main__":
    unittest.main()
