"""With --diff, each gate judges what the change wrote and leaves the rest alone."""
import unittest

from repo import Repo

OLD = """package demo

fun old(a: Int): Int {
    val x = a + 1
    val y = x * 2
    return y - 3
}

fun other(a: Int): Int {
    val x = a + 1
    return x
}
"""
CODE = "src/main/kotlin/demo/Code.kt"


class Diff(unittest.TestCase):
    def setUp(self):
        self.repo = Repo(self)
        self.repo.write(CODE, OLD)
        self.base = self.repo.commit()

    def change_other(self):
        """Rewrites line 10, in `other`."""
        self.repo.write(CODE, OLD.replace("fun other(a: Int): Int {\n    val x = a + 1", "fun other(a: Int): Int {\n    val x = a + 2"))

    def test_committed_uncommitted_and_untracked_files_are_all_touched(self):
        self.repo.write("src/A.kt", "val a = 1\n")
        self.repo.commit()
        self.change_other()
        self.repo.write("src/B.kt", "val b = 1\n")
        code, out, _ = self.repo.script("touched.py", self.base)
        self.assertEqual((code, out.split()), (0, ["src/A.kt", "src/B.kt", CODE]))

    def test_without_base_the_branch_is_compared_with_main(self):
        self.repo.git("checkout", "-q", "-b", "feature")
        self.change_other()
        self.repo.commit()
        self.assertEqual(self.repo.script("touched.py")[1].split(), [CODE])

    def test_no_change_and_an_unknown_base_are_not_confused(self):
        self.assertEqual(self.repo.script("touched.py", self.base)[:2], (1, ""))
        code, out, err = self.repo.script("touched.py", "nowhere")
        self.assertNotEqual(err, "")

    def test_crap_judges_the_touched_function_only(self):
        report = self.repo.write("kover.xml", f"""<report><package name="demo">
          <class name="demo/CodeKt" sourcefilename="Code.kt">{method('old', 4)}{method('other', 10)}</class>
          <class name="elsewhere/CodeKt" sourcefilename="Code.kt">{method('namesake', 10)}</class>
          </package></report>""")
        self.change_other()
        code, out, _ = self.repo.script("crap", f"--diff={self.base}", report)
        self.assertEqual(code, 1)
        self.assertIn("CodeKt.other", out)
        self.assertNotIn("CodeKt.old", out)
        self.assertNotIn("namesake", out)

    def test_deleting_a_line_touches_its_function(self):
        report = self.repo.write("kover.xml", f"""<report><package name="demo">
          <class name="demo/CodeKt" sourcefilename="Code.kt">{method('old', 4)}{method('other', 9)}</class></package></report>""")
        self.repo.write(CODE, OLD.replace("    val y = x * 2\n", ""))
        _, out, _ = self.repo.script("crap", f"--diff={self.base}", report)
        self.assertIn("CodeKt.old", out)
        self.assertNotIn("CodeKt.other", out)

    def test_mutants_count_on_changed_lines_only(self):
        report = self.repo.write("mutations.xml", "<mutations>" + mutant(5) + mutant(10) + "</mutations>")
        self.change_other()
        code, out, _ = self.repo.script("mutants", f"--diff={self.base}", report)
        self.assertEqual(code, 1)
        self.assertIn("Code.kt:10", out)
        self.assertNotIn("Code.kt:5 ", out)

    def test_dry_wants_a_touched_function_in_the_pair(self):
        copy = OLD.replace("fun old", "fun copy").split("fun other")[0].replace("package demo\n", "package demo.copy\n")
        self.repo.write("src/main/kotlin/demo/Copy.kt", copy)
        base = self.repo.commit()
        self.assertEqual(self.repo.script("dry", "src")[0], 1)
        self.change_other()
        self.assertEqual(self.repo.script("dry", f"--diff={base}", "src")[0], 0)
        self.assertEqual(self.repo.script("dry", f"--diff={self.base}", "src")[0], 1)

    def test_detekt_keeps_changed_lines_and_findings_about_a_touched_function(self):
        path = self.repo.path / CODE
        rows = "".join(f'<error line="{n}" message="m{n}" source="detekt.{rule}"/>'
                       for n, rule in ((3, "LongMethod"), (5, "Magic"), (9, "LongMethod"), (10, "Magic"), (11, "Magic")))
        report = self.repo.write("detekt.xml", f'<checkstyle><file name="{path}">{rows}</file></checkstyle>')
        self.change_other()
        code, out, _ = self.repo.script("findings", "detekt", report, f"--diff={self.base}")
        self.assertEqual(code, 1)
        self.assertEqual([m for m in ("m3", "m5", "m9", "m10", "m11") if m in out], ["m9", "m10"])

    def test_cpd_keeps_copies_with_a_changed_line(self):
        path = self.repo.path / CODE
        block = lambda first, last: (f'<duplication tokens="{first}0"><file path="{path}" line="{first}" endline="{last}"/>'
                                     f'<file path="/x/Y.kt" line="1" endline="3"/></duplication>')
        report = self.repo.write("cpd.xml", f'<pmd-cpd xmlns="https://pmd.example">{block(3, 6)}{block(9, 11)}</pmd-cpd>')
        self.change_other()
        code, out, _ = self.repo.script("findings", "cpd", report, f"--diff={self.base}")
        self.assertEqual(code, 1)
        self.assertIn("90 copied", out)
        self.assertNotIn("30 copied", out)

    def test_missing_report_is_a_usage_error(self):
        self.assertEqual(self.repo.script("findings", "detekt", "nope.xml", "--diff")[0], 2)


def method(name, line):
    return (f'<method name="{name}" desc="" line="{line}"><counter type="LINE" missed="9" covered="0"/>'
            f'<counter type="COMPLEXITY" missed="9" covered="0"/></method>')


def mutant(line):
    return (f'<mutation status="SURVIVED"><sourceFile>Code.kt</sourceFile><mutatedClass>demo.CodeKt</mutatedClass>'
            f'<mutatedMethod>f</mutatedMethod><lineNumber>{line}</lineNumber><description>d</description></mutation>')


if __name__ == "__main__":
    unittest.main()
