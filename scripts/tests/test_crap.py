"""Behaviour tests for scripts/crap. Run: python3 -m unittest discover -s scripts/tests"""
import json
import subprocess
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
CRAP = HERE.parent / "crap"
KOVER = HERE / "fixtures" / "kover.xml"
DETEKT = HERE / "fixtures" / "detekt.xml"


def run(*args):
    proc = subprocess.run(
        [sys.executable, str(CRAP), *map(str, args)],
        capture_output=True, text=True,
    )
    return proc.returncode, proc.stdout, proc.stderr


def scores(*args):
    code, out, err = run("--json", *args)
    assert out, err
    rows = json.loads(out)["functions"]
    return code, {r["function"]: r for r in rows}


class CrapScore(unittest.TestCase):
    def test_fully_covered_function_scores_its_complexity(self):
        _, rows = scores(KOVER)
        self.assertEqual(rows["com.acme.bike.Mileage.next"]["crap"], 2.0)

    def test_uncovered_function_scores_complexity_squared_plus_complexity(self):
        _, rows = scores(KOVER)
        self.assertEqual(rows["com.acme.bike.Mileage.classify"]["crap"], 30.0)

    def test_partial_line_coverage_uses_the_formula(self):
        _, rows = scores(KOVER)
        self.assertAlmostEqual(rows["com.acme.bike.Mileage.half"]["crap"], 6.8, places=1)

    def test_branch_coverage_can_be_chosen(self):
        _, rows = scores("--coverage", "branch", KOVER)
        self.assertAlmostEqual(rows["com.acme.bike.Mileage.half"]["crap"], 4.12, places=2)

    def test_lambda_bodies_are_scored_as_real_code(self):
        _, rows = scores(KOVER)
        self.assertEqual(rows["com.acme.bike.Mileage.render$lambda$0"]["crap"], 90.0)

    def test_compiler_generated_bridges_are_ignored(self):
        _, rows = scores(KOVER)
        self.assertNotIn("com.acme.bike.Mileage.classify$default", rows)

    def test_missing_complexity_counter_falls_back_to_branches(self):
        _, rows = scores(KOVER)
        row = rows["com.acme.bike.Kover.noComplexityCounter"]
        self.assertEqual((row["complexity"], row["crap"]), (4, 20.0))


class Gate(unittest.TestCase):
    def test_exits_non_zero_and_lists_offenders(self):
        code, out, _ = run(KOVER)
        self.assertEqual(code, 1)
        self.assertIn("com.acme.bike.Mileage.classify", out)
        self.assertNotIn("com.acme.bike.Mileage.next ", out)

    def test_exits_zero_when_everything_is_under_threshold(self):
        code, _, _ = run("--threshold", "100", KOVER)
        self.assertEqual(code, 0)

    def test_exclusion_pattern_removes_functions_from_the_gate(self):
        code, _, _ = run("--exclude", r"lambda|classify|noComplexity", KOVER)
        self.assertEqual(code, 0)

    def test_location_omits_line_when_the_report_has_none(self):
        _, out, _ = run(KOVER)
        self.assertIn("(Kover.kt)", out)

    def test_missing_report_is_a_usage_error(self):
        code, _, err = run("does-not-exist.xml")
        self.assertEqual(code, 2)
        self.assertIn("does-not-exist.xml", err)


class Detekt(unittest.TestCase):
    def test_detekt_complexity_replaces_bytecode_complexity_when_known(self):
        _, rows = scores("--detekt", DETEKT, "--complexity", "detekt", KOVER)
        row = rows["com.acme.bike.Mileage.classify"]
        self.assertEqual((row["complexity"], row["crap"]), (3, 12.0))

    def test_functions_unknown_to_detekt_keep_bytecode_complexity(self):
        _, rows = scores("--detekt", DETEKT, "--complexity", "detekt", KOVER)
        self.assertEqual(rows["com.acme.bike.Mileage.next"]["complexity"], 2)

    def test_both_complexities_are_reported_side_by_side(self):
        _, rows = scores("--detekt", DETEKT, KOVER)
        row = rows["com.acme.bike.Mileage.classify"]
        self.assertEqual((row["bytecode_complexity"], row["detekt_complexity"]), (5, 3))


if __name__ == "__main__":
    unittest.main()
