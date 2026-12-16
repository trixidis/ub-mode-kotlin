# How the Kotlin gates stand in for crapper, dryer and mutator

Uncle Bob's tools read Clojure, Java, Go, TypeScript, Rust, Python and Swift.
None of them reads Kotlin: there is no `.kt` entry in their language tables
(`crapper/src/crapper/discover.py`, `dryer/src/dryer/discover.py`,
`mutator/src/mutator/sources.py`), and "kotlin" appears nowhere in the three
repositories. Pointing crapper at a Kotlin tree therefore scores nothing. Each
rule of "Then Make it Right" gets a Kotlin equivalent:

| ub-mode rule | upstream tool | Kotlin / Android gate |
|---|---|---|
| Every function under CRAP 10 | crapper | Kover XML (JaCoCo engine) + `scripts/crap`; Detekt `CyclomaticComplexMethod` ≤ 10 |
| No duplication ranking 0.8 or above | dryer | `scripts/dry` (0.8 Jaccard) + PMD CPD `cpdCheck` (exact copies ≥ 50 tokens) |
| Cover the uncovered, kill the survivors, delete dead code | mutator | Pitest (`info.solidsoft.pitest` / `pl.droidsonroids.pitest`) + `scripts/mutants` |

All gates are deterministic and exit non-zero on failure. `scripts/gates` runs
them in order for one module.

Versions validated (December 2026): Kotlin 2.3.0, AGP 8.13.2, Gradle 8.14.3,
Kover 0.9.4 with JaCoCo 0.8.16, Detekt 1.23.8, CPD Gradle plugin 3.5 with
PMD 7.30.0, Pitest 1.31.0, `info.solidsoft.pitest` 1.19.0,
`pl.droidsonroids.pitest` 0.3.0.

## 1. CRAP: bytecode complexity versus Detekt

`scripts/crap` computes `CRAP = CC² × (1 − coverage)³ + CC` per method of a
Kover XML report (JaCoCo format), with LINE coverage by default
(`--coverage branch|instruction` to change it).

### Use Kover's JaCoCo engine

Kover's default engine writes INSTRUCTION, BRANCH and LINE counters per
method, but **no COMPLEXITY counter and no line number**. `scripts/crap` then
falls back to `branches / 2 + 1`. With `kover { useJacoco("0.8.16") }` the
report carries JaCoCo's real cyclomatic complexity. On BikeManagerKmp
`:shared` (same tests, same code):

| Kover engine | classes (source files) in the report | methods scored | CRAP ≥ 10 |
|---|---|---|---|
| default (IntelliJ), fallback CC | 307 (107) | 948 | 115 |
| JaCoCo 0.8.16 | 385 (121) | 1236 | 92 |

The JaCoCo engine also reports more of the code: 14 source files are missing
from the default engine's report, so their functions escape the gate.

### Why bytecode CC differs from source CC

JaCoCo measures the compiled method. Kotlin compiles one source function into
several methods and adds branches of its own. Detekt's
`CyclomaticComplexMethod` measures the source function. Measured on
BikeManagerKmp `:shared`, 229 functions known to both (Detekt profile
`complexity-all.yml`, threshold 1, against the JaCoCo report):

| bytecode CC − Detekt CC | functions |
|---|---|
| equal | 115 (50 %) |
| bytecode higher (+1 … +5) | 49 |
| bytecode lower (−1 … −36) | 65 |

**Bytecode lower:** a lambda body compiles to its own method
(`Foo$lambda$0`, `invokeSuspend` of a coroutine block, `ComposableSingletons`).
Detekt counts it in the enclosing function, JaCoCo does not. Extreme case:
`MaintenancesScreenContent` is 37 for Detekt and 1 for JaCoCo, because all of
its decisions sit in Compose content lambdas; `App` is 13 against 2.

**Bytecode higher:** branches nobody wrote. A `@Composable` function gets
`$changed`/`$default` bitmask checks for skipping and default arguments
(`InputField`: 16 against 12; `Fab`: 9 against 4); `?.` and `?:` each add a
null branch; `&&`/`||` chains and `when` on strings compile to extra jumps.
JaCoCo filters some of this (Kotlin `!!`, `lateinit`, `when` on sealed
types, `$default` bridges, coroutine state machines, recent Compose code) but
not all of it.

### What the gate uses

* **CRAP on bytecode** (the default). Coverage is measured on the same
  compiled method, so CC and coverage describe the same unit. A lambda that is
  complex and untested is reported under its own `$lambda` name: the fix
  belongs in the function before the `$`.
* **Detekt `CyclomaticComplexMethod`, threshold 10**, on the source. It sees
  the whole function, lambdas included, which bytecode CRAP cannot. At 100 %
  coverage CRAP equals CC, so CC 10 is also the most any function can have and
  still pass the CRAP gate.
* `scripts/crap --detekt complexity.xml` prints both values side by side.
  `--complexity detekt` scores CRAP with the source CC where Detekt knows the
  function. It is not the default: lambda complexity is then counted twice (in
  the function from Detekt, in the `$lambda` method from JaCoCo). On
  BikeManagerKmp it reports 275 offenders against 92.
* Methods the compiler writes alone (`$default`, `access$`, `<clinit>`,
  `$values`, `getEntries`, `$$forInline`) are not scored; `--include-generated`
  scores them anyway. `--exclude REGEX` exists for generated code you do not
  own (SQLDelight, Hilt); prefer Kover's own `filters` so the coverage report
  agrees.

## 2. Duplication: why CPD alone cannot express dryer's 0.8

dryer normalizes each function (locals, literals and incidental names vanish,
called functions stay), fingerprints its structure and reports pairs whose
Jaccard similarity is ≥ 0.8. PMD CPD works differently: it reports the
longest runs of **identical** tokens that reach `minimumTokenCount`. Two facts
decide how close CPD can get:

1. **CPD does not normalize Kotlin.** `--ignore-identifiers` and
   `--ignore-literals` have no effect on the Kotlin lexer. Checked with the
   PMD 7.30.0 CLI on two five-line functions that differ only in their local
   names and literals (a pair dryer scores 1.0): 0 duplications with any
   combination of the flags; 1 duplication once the names are made identical.
   On BikeManagerKmp the flags change nothing either (same blocks with and
   without them, at 30, 50 and 100 tokens).
2. **A token threshold is a length, not a ratio.** A function of N tokens that
   was copied and then edited in k places is reported only if one untouched
   run is ≥ `minimumTokenCount`. With the edits spread out the longest run is
   about N / (k + 1). A 60-token function with 0.8 similarity has roughly 12
   tokens changed: renaming a single local breaks every run that crosses it.
   No token count makes CPD report "0.8 similar" and nothing else.

Sensitivity of CPD on BikeManagerKmp `:shared` (commonMain + androidMain):

| `minimumTokenCount` | duplications | duplicated tokens |
|---|---|---|
| 30 | 56 | 2231 |
| 50 | 5 | 363 |
| 100 | 0 | 0 |

50 tokens is about six to eight lines of Kotlin, the same order as dryer's
default minimum of four lines with most of the body shared; below that, CPD
mostly reports repeated Compose modifier chains and `when` arms.

So the gate is two tools:

* **`scripts/dry`** carries the 0.8 rule. It applies dryer's idea to Kotlin:
  every function of four lines or more is a unit, locals/parameters/
  properties/types become `ID`, literals become `NUM`/`STR`/`CHAR`, comments
  disappear, a called name stays (`filter(`, `.map {`), and every run of five
  normalized tokens is a fingerprint. Score = shared fingerprints / all
  fingerprints of the two units. Test source sets are skipped unless
  `--include-tests`.
* **`cpdCheck` at 50 tokens** catches what a function-level unit misses:
  pasted fragments inside longer functions, across function boundaries, or in
  top-level declarations (theme colour tables, for instance).

On BikeManagerKmp `:shared` the two overlap on three of CPD's five finds
(`formatMaintenanceValue`/`formatValue`, the three `get*Maintenances` queries
of `MaintenanceRepositoryImpl`, `signInWithGoogle`/`signInWithApple`). CPD
alone reports a pasted `GoogleSignInButtonContent(...)` call inside
`LoginScreen` and the two colour-scheme tables of `Theme.kt`, which are
properties, not functions. `scripts/dry` alone reports 15 pairs of renamed
copies, among them the four `ErrorHandler.is*Error` predicates (score 1.0,
each with its own keyword list) and `AppleSignInButton`, duplicated between
`androidMain` and `iosMain` (`scripts/dry` also reads `iosMain`, which the
example `cpdCheck` source set does not).

## 3. Mutation testing: Pitest, open source, with Kotlin filters

| option | status | decision |
|---|---|---|
| `pitest/pitest-kotlin` | Never released (pom `0.1-SNAPSHOT`), last commit 2023-03-01; its README says "This plugin is not maintained" and points to Arcmutate | not used |
| Arcmutate Kotlin plugin `com.groupcdg.pitest:pitest-kotlin-plugin` 1.1.6 | Maven Central pom licence: "CDG Pitest Licence — Usage requires the purchase (or grant) of a licence key" | optional, if you hold a licence |
| Pitest 1.31.0 alone | open source (Apache 2.0), mutates any JVM bytecode | **used** |

Pitest without the Kotlin plugin mutates code the compiler wrote. Most of it
is removed by configuration, shown in every example module:

* `avoidCallsTo`: `kotlin.jvm.internal` (null-check intrinsics),
  `kotlin.ResultKt` (`throwOnFailure` in every coroutine state machine),
  `kotlinx.coroutines`, logging libraries;
* `excludedClasses`: `*$$inlined$*`, the bodies of other libraries' inline
  functions copied into your classes (`Comparisons.kt`, `KoinComponent.kt`
  mutants otherwise show up as yours);
* `excludedMethods`: data-class `equals`/`hashCode`/`toString`/
  `componentN`/`copy`.

On BikeManagerKmp's domain layer these filters take the run from 267 to 237
mutants: 18 `throwOnFailure` mutants and 3 inlined-library mutants disappear,
and no killed mutant is lost (112 killed in both runs).

What remains Kotlin-specific, and what to do with it:

* `replaced return value with null` on a `suspend` function returning
  `Result<Unit>` or `Unit` survives a test that only checks `isSuccess`:
  `Result` is an inline class, and a boxed `null` reads as `success(null)`.
  Assert the value (`assertEquals(Unit, result.getOrThrow())`). This is the
  rule in SKILL.md.
* A public property of a `value class` compiles to a boxed `getValue()` that
  Kotlin callers never call; its mutant is NO_COVERAGE forever. Keep the
  wrapped value private and give the class the operations it needs (see
  `examples/jvm-sample`).
* Pitest's own percentage threshold (`mutationThreshold`) lets survivors
  through as long as the ratio holds. ub-mode wants zero, so the gate is
  `scripts/mutants`, which fails on any SURVIVED or NO_COVERAGE mutant and
  lists file:line, mutator and function. `--allow-uncovered` is there for a
  first pass on legacy code; `--only com.example.domain` narrows the gate.

With a licence, add Arcmutate on top: `dependencies { pitest("com.groupcdg.pitest:pitest-kotlin-plugin:1.1.6") }`
plus the licence file at the project root; the rest of the setup is unchanged.

### Android and KMP specifics

* `pl.droidsonroids.pitest` runs Pitest on Android unit tests (one task per
  variant: `pitestDebug`). It depends on AGP 8.5.1: declare it in the root
  `plugins {}` block next to your AGP, not only in the module, or the module's
  newer AGP DSL stops compiling.
* In a KMP module with `androidTarget()` the plugin does not find the Kotlin
  classes of the Android target (`build/tmp/kotlin-classes/debug`) and Pitest
  stops with "No mutations found". `additionalMutableCodePaths` fixes it.
* On API 37+ use `compileSdk { version = release(37) { minorApiLevel = 0 } }`:
  with `compileSdk = 37` the plugin looks for `platforms/android-37/android.jar`
  while the SDK installs `platforms/android-37.0`.
* Pure JVM code (a `kotlin("jvm")` module) uses `info.solidsoft.pitest`
  (validated in `examples/jvm-sample`). That plugin works from the `java`
  plugin's `main`/`test` source sets; a KMP module with only a `jvm()` target
  has none, and was not tried here. Keeping the domain in a `kotlin("jvm")`
  module is the tested route.
