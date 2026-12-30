# ub-mode-kotlin

A Kotlin / Android / Kotlin Multiplatform fork of
[unclebob/ub-mode](https://github.com/unclebob/ub-mode), the agent skill by
Robert C. Martin (Uncle Bob) that enforces disciplined software engineering
principles when writing or changing code.

`ub-mode` is loosely based on portions of [@poteto](https://github.com/poteto)'s
rules (`poteto-mode` / `pstack`), reduced and paired with deterministic
quality-gate tools. This fork keeps the skill, its three phases and its
wording, and replaces the gate tools, which do not read Kotlin, with Gradle
gates that fail the build:

1. **First Make it Work**: unchanged. Laziness Protocol, Foundational
   Thinking, TDD, Redesign From First Principles, Attack the Premise, Subtract
   Before You Add, Outcome-Oriented Execution, Build the Lever, and
   Architecture (Model the Domain, Boundary Discipline, Type System
   Discipline, Make Operations Idempotent, Separate Before Serializing Shared
   State).
2. **Then Make it Right**: Fix Root Causes, Sequence Work into Verifiable
   Units, Test Behavior (Not Implementation), the gates below, and Refactoring.
3. **Practice**: Keep a Log, Guard the Context Window, Worktree Cleanup, and
   Commit and Push in small ordered commits, with green gates.

## Gates

| ub-mode rule | upstream tool | here |
|---|---|---|
| Every function under CRAP 10 | [crapper](https://github.com/unclebob/crapper) | [Kover](https://github.com/Kotlin/kotlinx-kover) XML (JaCoCo engine) + [`scripts/crap`](scripts/crap); [Detekt](https://detekt.dev) `CyclomaticComplexMethod` ≤ 10 |
| No duplication at 0.8 similarity or above | [dryer](https://github.com/unclebob/dryer) | [`scripts/dry`](scripts/dry) (0.8 Jaccard, dryer's approach applied to Kotlin) + [PMD CPD](https://pmd.github.io/pmd/pmd_userdocs_cpd.html) (exact copies ≥ 50 tokens) |
| Cover the uncovered, kill the survivors, delete dead code | [mutator](https://github.com/unclebob/mutator) | [Pitest](https://pitest.org) (`info.solidsoft.pitest` for JVM, `pl.droidsonroids.pitest` for Android/KMP) + [`scripts/mutants`](scripts/mutants) |

```bash
scripts/gates --diff           # judge the code this branch changed, committed or not
scripts/gates --diff HEAD~3    # ... or the code changed since a commit
scripts/gates --fast --diff    # without mutation testing: after each edit (agent hook)
scripts/gates                  # the whole module, old code included
UB_MODULE=:shared UB_VARIANT=Debug scripts/gates --diff   # a KMP / Android module
```

`scripts/gates` runs the guards (below), detekt, tests + Kover, `crap`,
`cpdCheck`, `dry`, then pitest + `mutants`. It keeps going after a failure so
every problem comes back at once, and exits 1 naming the failed gates. The
scripts are standalone Python 3 (standard library only) with their own tests
(`python3 -m unittest discover -s scripts/tests`).

With `--diff`, a finding counts when the change wrote it: a changed line for
Detekt, mutants and guards, a touched function for CRAP, `dry` and Detekt's
whole-function rules, a changed line in either copy for CPD. The module's
tests all run, and a red one fails wherever it is. Modules that depend on this
one are not tested: run the gates there too (`UB_MODULE`).

## Guards: a fixed defect cannot come back

A rule in a Markdown file can be misread, skipped or forgotten. A guard is
executable, and lives in `config/guards/<name>/guard.json` of your project:

```json
{"why": "the domain must not read the clock: pass the date in",
 "pattern": "LocalDate\\s*\\.\\s*now\\s*\\(\\s*\\)", "paths": "*/domain/*.kt"}
```

with `bad.txt`, the defect the pattern must catch, and `good.txt`, the fix it must let
through. Or, for a defect no pattern describes, a regression or architecture
test that must stay in place and enabled:

```json
{"why": "a long ride crashed the odometer",
 "test": "app/src/test/kotlin/dev/ubmode/garage/domain/GarageTest.kt", "name": "riding never overflows"}
```

`--diff` also fails when a commit called `fix` changes production Kotlin and
the change adds no guard. What it does not prove: that the guarding test
failed before the fix, or that a test keeps its assertions. Read those.

Why each gate looks the way it does (bytecode versus source complexity, why no
CPD token count equals dryer's 0.8, why open-source Pitest rather than the
unmaintained pitest-kotlin or the licensed Arcmutate plugin):
[docs/gates.md](docs/gates.md). The gates run on real code, including a
Compose Multiplatform app: [docs/validation.md](docs/validation.md).

## Installation in a project

On macOS or Linux, from a clone of this repository:

```bash
./install ~/dev/my-app --module :shared --variant Debug
```

It copies the scripts to `tools/ub-mode-kotlin/`, the skill and the hook to
`.claude/`, the Detekt configuration to `config/detekt/` (yours is kept if
there is one), and registers the hook next to your own settings. Run it again
to update.

Then, once, add the plugin versions from
[`examples/root.build.gradle.kts`](examples/root.build.gradle.kts) to the root
build, and to the module the blocks of
[`examples/kmp-module`](examples/kmp-module/build.gradle.kts) (KMP with an
Android target), [`examples/android-app`](examples/android-app/app/build.gradle.kts)
(Android application), [`examples/android-module`](examples/android-module/build.gradle.kts)
(Android library) or [`examples/jvm-sample`](examples/jvm-sample/build.gradle.kts)
(pure Kotlin/JVM). Commit, and restart Claude Code in the project.

### What happens while an agent works

* After each edit of a Kotlin file: `gates --fast` on what the session changed.
* When Claude wants to finish: the full gates on what the session changed,
  committed or not. A failure sends Claude back to work, three times at most;
  then you get the verdict.
* If the session changed the rules that judge it (Detekt configuration, gate
  blocks of the build files, vendored scripts, hook, existing guards, a new
  `@Suppress`), Claude is told to put them back. To change a rule, do it
  yourself between two sessions.

This stops an agent that forgets or takes a shortcut. It is not a sandbox: a
process with your rights can still remove the hook. For another agent than
Claude Code, run `scripts/gates --diff` yourself on what it leaves.

### In CI, later

[`examples/github/workflows/ub-gates.yml`](examples/github/workflows/ub-gates.yml)
runs the whole-module gates on a pull request. Nothing above needs it.

On an existing code base, expect the whole-module gates to fail at first (see
BikeManagerKmp in docs/validation.md); `--diff` leaves that debt alone until
its code is touched.

## Requirements

JDK 17+, Gradle 8.x, Git, Python 3.8+ (standard library only), bash 3.2+ (the one macOS ships).
Validated with Kotlin 2.3.0,
AGP 8.13.2, Gradle 8.14.3, Kover 0.9.4 / JaCoCo 0.8.16, Detekt 1.23.8,
CPD plugin 3.5 / PMD 7.30.0, Pitest 1.31.0.

## Credits and licence

The skill, its principles and the idea of pairing them with deterministic
gates are Robert C. Martin's: [unclebob/ub-mode](https://github.com/unclebob/ub-mode)
and its companion tools [crapper](https://github.com/unclebob/crapper),
[dryer](https://github.com/unclebob/dryer),
[mutator](https://github.com/unclebob/mutator) and
[uml-viewer](https://github.com/unclebob/uml-viewer). `scripts/crap`,
`scripts/dry` and `scripts/mutants` follow those tools' formulas and
thresholds, rewritten for Kotlin's reports and syntax. The upstream history
is kept in this repository.

MIT licence, unchanged: see [LICENSE](LICENSE) (Copyright (c) 2026 Robert C.
Martin). The changes made in this fork are released under the same licence.
