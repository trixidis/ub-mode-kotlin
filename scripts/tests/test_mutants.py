"""Behaviour tests for scripts/mutants."""
import subprocess
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
MUTANTS = HERE.parent / "mutants"
REPORT = HERE / "fixtures" / "mutations.xml"


def run(*args):
    proc = subprocess.run([sys.executable, str(MUTANTS), *map(str, args)], capture_output=True, text=True)
    return proc.returncode, proc.stdout, proc.stderr


class Mutants(unittest.TestCase):
    def test_survivors_fail_the_gate_with_their_location(self):
        code, out, _ = run(REPORT)
        self.assertEqual(code, 1)
        self.assertIn("SURVIVED", out)
        self.assertIn("Mileage.kt:42", out)
        self.assertIn("changed conditional boundary", out)

    def test_uncovered_mutants_are_listed_as_work_to_do(self):
        _, out, _ = run(REPORT)
        self.assertIn("NO_COVERAGE", out)
        self.assertIn("Mileage.kt:21", out)

    def test_killed_and_timed_out_mutants_are_not_listed(self):
        _, out, _ = run(REPORT)
        self.assertNotIn("Mileage.kt:11", out)
        self.assertNotIn("Mileage.kt:60", out)

    def test_score_counts_timeouts_as_kills(self):
        _, out, _ = run(REPORT)
        self.assertIn("killed 2 of 4", out)

    def test_uncovered_can_be_tolerated_while_survivors_still_fail(self):
        code, out, _ = run("--allow-uncovered", REPORT)
        self.assertEqual(code, 1)
        self.assertNotIn("Mileage.kt:21", out)

    def test_clean_report_passes(self):
        code, _, _ = run("--only", "com.acme.bike.Mileage.next", REPORT)
        self.assertEqual(code, 0)

    def test_missing_report_is_a_usage_error(self):
        code, _, err = run("nope.xml")
        self.assertEqual((code, "nope.xml" in err), (2, True))


if __name__ == "__main__":
    unittest.main()
