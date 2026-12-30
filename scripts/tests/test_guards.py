"""Behaviour tests for scripts/guards: a fixed defect cannot come back."""
import json
import unittest

from repo import Repo

DEFECT = "package demo\n\nfun load() {\n    GlobalScope.launch { }\n}\n"
FIXED = "package demo\n\nsuspend fun load() {\n    // not GlobalScope.launch\n}\n"
CODE = "src/main/kotlin/demo/Load.kt"
TEST = "src/test/kotlin/demo/LoadTest.kt"


class Guards(unittest.TestCase):
    def setUp(self):
        self.repo = Repo(self)
        self.repo.write(CODE, FIXED)
        self.base = self.repo.commit()

    def guard(self, folder="no-global-scope", bad=DEFECT, good=FIXED, **rule):
        rule = rule or {"pattern": r"GlobalScope\s*\.\s*launch"}
        self.repo.write(f"config/guards/{folder}/guard.json", json.dumps({"why": "leaks", **rule}))
        if "pattern" in rule:
            self.repo.write(f"config/guards/{folder}/bad.txt", bad)
            self.repo.write(f"config/guards/{folder}/good.txt", good)

    def guards(self, *args):
        code, out, err = self.repo.script("guards", *args)
        return code, out + err

    def test_the_defect_coming_back_is_refused_with_its_place(self):
        self.guard()
        self.assertEqual(self.guards()[0], 0)   # a comment is not code
        self.repo.write(CODE, DEFECT)
        code, out = self.guards()
        self.assertEqual(code, 1)
        self.assertIn(f"{CODE}:4", out)

    def test_with_diff_old_occurrences_wait_until_their_line_is_touched(self):
        self.repo.write(CODE, DEFECT)
        base = self.repo.commit()
        self.guard()
        self.assertEqual(self.guards(f"--diff={base}")[0], 0)
        self.repo.write(CODE, DEFECT.replace("launch { }", "launch { work() }"))
        self.assertEqual(self.guards(f"--diff={base}")[0], 1)

    def test_a_guard_that_proves_nothing_is_refused(self):
        self.guard(bad=FIXED)
        self.assertIn("misses bad.txt", self.guards()[1])
        self.guard(good=DEFECT)
        self.assertIn("also catches good.txt", self.guards()[1])

    def test_a_guarding_test_must_exist_and_run(self):
        self.guard("km", test=TEST, name="loads once")
        self.assertIn("is gone", self.guards()[1])
        body = "class LoadTest {\n    @Test\n    fun `loads once`() { }\n}\n"
        self.repo.write(TEST, body)
        self.assertEqual(self.guards()[0], 0)
        for disabled in (body.replace("@Test", "@Ignore @Test"), "@Ignore\n" + body):
            self.repo.write(TEST, disabled)
            self.assertIn("disabled", self.guards()[1])

    def test_a_fix_commit_owes_a_guard(self):
        self.repo.write(CODE, FIXED + "\nval x = 1\n")
        self.repo.commit("fix(load): no leak")
        code, out = self.guards(f"--diff={self.base}")
        self.assertEqual(code, 1)
        self.assertIn("nothing stops it from coming back", out)
        self.guard()
        self.assertEqual(self.guards(f"--diff={self.base}")[0], 0)

    def test_a_fix_outside_production_kotlin_owes_nothing(self):
        self.repo.write("README.md", "typo")
        self.repo.commit("fix: typo")
        self.assertEqual(self.guards(f"--diff={self.base}")[0], 0)


if __name__ == "__main__":
    unittest.main()
