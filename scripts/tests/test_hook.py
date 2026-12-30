"""Behaviour tests for the Claude Code hook, installed by ./install, with stub gates.

The stub fails when a Kotlin file contains BAD and logs its arguments.
UB_TEST_BASH runs everything with another bash (macOS ships 3.2).
"""
import json
import os
import shutil
import subprocess
import unittest

from repo import ROOT, Repo

BASH = os.environ.get("UB_TEST_BASH") or shutil.which("bash")
STUB = """echo "$@" >> "$(git rev-parse --git-dir)/calls"
if grep -rq BAD --include=*.kt src; then echo "ub-gates: FAIL (stub)" >&2; exit 1; fi
"""
CODE = "src/main/kotlin/Code.kt"
DETEKT = "config/detekt/detekt.yml"


class Hook(unittest.TestCase):
    def setUp(self):
        self.repo = Repo(self)
        self.repo.write("settings.gradle.kts", "")
        self.repo.write("build.gradle.kts", 'dependencies {\n    implementation("a:b:1")\n}\npitest {\n    threads.set(4)\n}\n')
        self.repo.write(CODE, "val a = 1\n")
        self.repo.write(".claude/settings.json", json.dumps({"model": "x", "hooks": {"Stop": [{"hooks": [{"command": "mine"}]}]}}))
        self.install = subprocess.run([BASH, str(ROOT / "install"), str(self.repo.path)], capture_output=True, text=True)
        self.repo.write("tools/ub-mode-kotlin/scripts/gates", STUB)
        self.base = self.repo.commit()
        self.fire("SessionStart")

    def fire(self, event, session="s", **tool):
        env = {**os.environ, "CLAUDE_PROJECT_DIR": str(self.repo.path)}
        for name in ("UB_MODE_HOME", "UB_SCOPE", "UB_STOP_RETRIES"):
            env.pop(name, None)
        run = subprocess.run([BASH, ".claude/hooks/ub-gates.sh"], cwd=self.repo.path, env=env, capture_output=True, text=True,
                             input=json.dumps({"hook_event_name": event, "session_id": session, "tool_input": tool}))
        return run.returncode, run.stdout + run.stderr

    def calls(self):
        log = self.repo.path / ".git/calls"
        return log.read_text().splitlines() if log.exists() else []

    def test_install_keeps_the_users_settings_and_can_run_twice(self):
        self.assertEqual(self.install.returncode, 0, self.install.stderr)
        subprocess.run([BASH, str(ROOT / "install"), str(self.repo.path)], check=True, capture_output=True)
        settings = json.loads((self.repo.path / ".claude/settings.json").read_text())
        self.assertEqual(settings["model"], "x")
        self.assertEqual(len(settings["hooks"]["Stop"]), 2)

    def test_nothing_changed_runs_nothing(self):
        self.assertEqual(self.fire("Stop"), (0, ""))
        self.assertEqual(self.calls(), [])

    def test_bad_code_blocks_even_when_committed(self):
        self.repo.write(CODE, "val a = BAD\n")
        self.repo.commit()
        self.assertEqual(self.fire("Stop")[0], 2)
        self.assertEqual(self.calls(), [f"--diff {self.base}"])

    def test_good_code_is_judged_once(self):
        self.repo.write(CODE, "val a = 2\n")
        code, out = self.fire("Stop")
        self.assertEqual((code, json.loads(out)["systemMessage"]), (0, "ub-gates: OK"))
        self.repo.commit()
        self.assertEqual(self.fire("Stop"), (0, ""))
        self.assertEqual(len(self.calls()), 1)

    def test_a_fix_commit_is_judged_again(self):
        self.repo.write(CODE, "val a = 2\n")
        self.fire("Stop")
        self.repo.commit("fix: a")
        self.fire("Stop")
        self.assertEqual(len(self.calls()), 2)

    def test_after_the_retries_the_user_is_told_and_the_next_change_is_judged(self):
        self.repo.write(CODE, "val a = BAD\n")
        self.assertEqual([self.fire("Stop")[0] for _ in range(3)], [2, 2, 2])
        code, out = self.fire("Stop")
        self.assertEqual(code, 0)
        self.assertIn("over to you", json.loads(out)["systemMessage"])
        self.assertEqual(self.fire("Stop"), (0, ""))
        self.repo.write(CODE, "val b = BAD\n")
        self.assertEqual(self.fire("Stop")[0], 2)

    def test_weakening_a_rule_blocks_even_when_committed(self):
        original = (self.repo.path / DETEKT).read_text()
        build = (self.repo.path / "build.gradle.kts").read_text()
        for name, text in ((DETEKT, original + "# looser\n"), ("build.gradle.kts", build.replace("(4)", "(1)")),
                           (CODE, '@Suppress("X")\nval a = 1\n'), ("tools/ub-mode-kotlin/scripts/crap", "")):
            with self.subTest(name):
                before = (self.repo.path / name).read_text()
                self.repo.write(name, text)
                self.repo.commit()
                code, out = self.fire("Stop")
                self.assertEqual(code, 2)
                self.assertIn(name, out)
                self.repo.write(name, before)
                self.repo.commit()
                self.assertEqual(self.fire("Stop")[0], 0)

    def test_dependencies_and_new_guards_are_free_but_a_guard_cannot_be_removed(self):
        build = (self.repo.path / "build.gradle.kts").read_text()
        self.repo.write("build.gradle.kts", build.replace("a:b:1", "a:b:2"))
        guard = self.repo.write("config/guards/g/guard.json", "{}")
        self.assertEqual(self.fire("Stop")[0], 0)
        self.repo.commit()
        self.fire("SessionStart", session="t")
        guard.unlink()
        code, out = self.fire("Stop", session="t")
        self.assertEqual(code, 2)
        self.assertIn("config/guards/g/guard.json", out)

    def test_an_edit_runs_the_fast_gates_on_kotlin_only(self):
        self.assertEqual(self.fire("PostToolUse", file_path="README.md")[0], 0)
        self.assertEqual(self.calls(), [])
        self.fire("PostToolUse", file_path="Code.kt")
        self.assertEqual(self.calls(), [f"--diff {self.base} --fast"])

    def test_missing_scripts_are_said_not_hidden(self):
        shutil.rmtree(self.repo.path / "tools")
        code, out = self.fire("Stop")
        self.assertEqual(code, 1)
        self.assertIn("NOT RUN", out)


if __name__ == "__main__":
    unittest.main()
