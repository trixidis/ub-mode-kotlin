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
scripts/gates            # all gates, mutation testing included: before a commit, in CI
scripts/gates --fast     # without mutation testing: after each edit (agent hook)
UB_MODULE=:shared UB_VARIANT=Debug scripts/gates   # a KMP / Android module
```

`scripts/gates` runs detekt, tests + Kover, `crap`, `cpdCheck`, `dry`, then
pitest + `mutants`. It keeps going after a failure so every problem comes back
at once, and exits 1 naming the failed gates. The three scripts are standalone
Python 3 (standard library only) with their own tests
(`python3 -m unittest discover -s scripts/tests`).

Why each gate looks the way it does (bytecode versus source complexity, why no
CPD token count equals dryer's 0.8, why open-source Pitest rather than the
unmaintained pitest-kotlin or the licensed Arcmutate plugin):
[docs/gates.md](docs/gates.md). The gates run on real code, including a
Compose Multiplatform app: [docs/validation.md](docs/validation.md).

## Installation in a project

1. **Skill.** Copy `SKILL.md` into your agent's skills directory as
   `ub-mode-kotlin/SKILL.md` (for example
   `~/.claude/skills/ub-mode-kotlin/SKILL.md`), then invoke `/ub-mode-kotlin`.
2. **Scripts and Detekt config.** Vendor them into the project:
   ```bash
   mkdir -p <project>/tools/ub-mode-kotlin <project>/config/detekt
   cp -r scripts <project>/tools/ub-mode-kotlin/
   cp examples/config/detekt/*.yml <project>/config/detekt/
   ```
3. **Gradle.** Add the plugin versions from
   [`examples/root.build.gradle.kts`](examples/root.build.gradle.kts) to the
   root build, then the blocks of
   [`examples/kmp-module`](examples/kmp-module/build.gradle.kts) (KMP with an
   Android target), [`examples/android-module`](examples/android-module/build.gradle.kts)
   (Android library) or [`examples/jvm-sample`](examples/jvm-sample/build.gradle.kts)
   (pure Kotlin/JVM) to the module to gate.
4. **Agent hook.** Copy [`examples/claude/hooks/ub-gates.sh`](examples/claude/hooks/ub-gates.sh)
   to `.claude/hooks/` and merge [`examples/claude/settings.json`](examples/claude/settings.json)
   into `.claude/settings.json` (add `"env": {"UB_MODULE": ":shared", "UB_VARIANT": "Debug"}`
   for a KMP/Android module). After an edit of a Kotlin file Claude Code runs
   `gates --fast`; before Claude ends its turn with Kotlin changes it runs the
   full gates. A failure exits 2 and sends the report back to Claude.
5. **CI.** Copy [`examples/github/workflows/ub-gates.yml`](examples/github/workflows/ub-gates.yml)
   to `.github/workflows/` and make the `ub-gates` check required in branch
   protection: a pull request that breaks a gate cannot be merged.

On an existing code base, expect every gate to fail at first (see
BikeManagerKmp in docs/validation.md). Narrow Pitest's `targetClasses` and
`scripts/mutants --only` to the package you are working on, and widen them as
it turns green.

## Requirements

JDK 17+, Gradle 8.x, Python 3 (tested with 3.13; standard library only), bash.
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
