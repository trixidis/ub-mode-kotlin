# Validation on real code

Three projects, December 2026, all on JDK 21, Gradle 8.14.3, Linux.

## 1. `examples/jvm-sample` (this repository)

A small domain written to pass, then broken on purpose.

```text
$ cd examples/jvm-sample && ../../scripts/gates
ub-gate detekt: OK
ub-gate tests+kover: OK
crap: OK - 0 of 6 functions at CRAP >= 10
ub-gate crap: OK
ub-gate cpd: OK
dry: OK - 0 pair(s) at similarity >= 0.8 among 1 functions
ub-gate dry: OK
ub-gate pitest: OK
mutants: OK - killed 12 of 12, 0 left to cover or kill
ub-gate mutants: OK
ub-gates: OK                                   (exit 0)
```

With `Bad.kt` added: `grade()` and `mark()`, two untested copies of the same
grading ladder with renamed locals and different literals:

```text
ub-gate detekt: FAIL      ReturnCount, MagicNumber
   56.0    7      -    0%  sample.BadKt.grade  (Bad.kt:4)
   56.0    7      -    0%  sample.BadKt.mark  (Bad.kt:15)
ub-gate crap: FAIL
ub-gate cpd: OK           the copy is renamed: CPD cannot see it
 1.00  grade (src/main/kotlin/sample/Bad.kt:3, 10 lines)
       mark (src/main/kotlin/sample/Bad.kt:14, 10 lines)
ub-gate dry: FAIL
mutants: FAIL - killed 12 of 46, 34 left to cover or kill
ub-gates: FAIL (detekt crap dry mutants)       (exit 1)
```

The Claude Code hook (`examples/claude/hooks/ub-gates.sh`) was fed simulated
events in the same project:

| event | exit | effect |
|---|---|---|
| PostToolUse, `README.md` | 0 | not Kotlin, nothing run |
| PostToolUse, clean `Service.kt` | 0 | `gates --fast` green |
| PostToolUse, `Bad.kt` (untested `grade()`) | 2 | report on stderr: `ub-gates: FAIL (detekt crap)` |
| Stop with `Bad.kt` in the tree, `UB_STOP_RETRIES=1` | 2, then 0 | blocks once, then "handing back to the user" |
| Stop, no Kotlin change | 0 | nothing run |

## 2. A classic Android library module

`examples/android-module/build.gradle.kts` applied to a throwaway
`com.android.library` + `org.jetbrains.kotlin.android` module (AGP 8.13.2,
compileSdk 37) holding the jvm-sample domain and its JUnit 4 tests:

```text
$ UB_MODULE=:feature UB_VARIANT=Debug scripts/gates
... crap: OK - 0 of 6 ... dry: OK ... mutants: OK - killed 12 of 12 ...
ub-gates: OK
```

Found on the way, and now written in the snippet: with `compileSdk = 37`
`pl.droidsonroids.pitest` looks for `platforms/android-37/android.jar`; the
minor-level DSL `compileSdk { version = release(37) { minorApiLevel = 0 } }`
makes it find `android-37.0`.

## 3. BikeManagerKmp `:shared` (KMP: Android + iOS, Compose Multiplatform)

Kotlin 2.3.0, AGP 8.13.2, compileSdk 37, Koin, SQLDelight, Firebase (GitLive),
coroutines; 24 test files in `commonTest` plus Roborazzi screenshot tests in
`androidUnitTest`. `examples/kmp-module/build.gradle.kts` applied verbatim
(Pitest target: `com.bikemanager.domain.*`), nothing else changed in the
project:

```text
$ UB_MODULE=:shared UB_VARIANT=Debug scripts/gates
ub-gate detekt: FAIL          461 weighted issues (default rule set + detekt.yml)
ub-gate tests+kover: OK
crap: FAIL - 92 of 1125 functions at CRAP >= 10
ub-gate cpd: FAIL             5 duplications of 50+ tokens
dry: FAIL - 20 pair(s) at similarity >= 0.8 among 219 functions
ub-gate pitest: OK
mutants: FAIL - killed 112 of 237, 125 left to cover or kill
ub-gates: FAIL (detekt crap cpd dry mutants)
```

Every gate runs on the real build and blocks, which is the point: this code
was written without them. What they point at:

* **crap**: 74 of the 92 offenders are in `ui` (Compose screens with no
  test: `InputField`, `InvoicePaper` CRAP 272, `BikesScreenContent` 210),
  8 in `domain`, 7 in `data`, 3 in `presentation`. Five are fully covered and
  still fail on complexity alone: `ErrorHandler.isAuthError` (CC 13),
  `handle`, `isDatabaseError`, `isNetworkError`, `isValidationError` (CC 12).
  38 offenders are lambdas or coroutine bodies (`$lambda$`, `invokeSuspend`).
* **dry**: the same four `ErrorHandler.is*Error` predicates score 1.0
  against each other: one function with a keyword list per error type would
  remove both the duplication and the CRAP failures. Also
  `AppleSignInButton` duplicated in `androidMain` and `iosMain` (37 lines,
  1.0), `handleError` in three ViewModels, the `get*Maintenances` queries.
* **mutants** (domain only): 6 survivors, e.g. `ErrorHandler.kt:63`
  `removed call to CrashReporter::recordException` (no test checks that the
  crash is reported), and `replaced return value with null` on
  `DeleteBikeUseCase`, `DeleteMaintenanceUseCase`, `SignOutUseCase` (tests
  check `isSuccess` only; see docs/gates.md); 119 NO_COVERAGE, mostly the
  use cases for notifications and account deletion, and PDF export.

Run times on this container (4 cores): tests + Kover 5 min cold, under 30 s
warm; Pitest on the domain about 20 s; `scripts/dry` 0.4 s; `scripts/crap`
under 1 s.

### Environment notes

* `org.robolectric:nativeruntime-dist-compat` (Roborazzi) hits Maven
  Central's per-IP download limit (HTTP 429) from shared CI addresses. The
  validation routed Maven Central through Google's mirror
  (`maven-central.storage-download.googleapis.com`) with a Gradle init script;
  cache `~/.gradle` in CI to avoid it.

## 4. `--diff` on BikeManagerKmp `:shared`

Same project (commit `f3b62f4`), set up with `./install` and the KMP blocks,
under bash 3.2 on Linux, 4 cores. The whole module still fails on old debt;
only the change is judged:

| change | result | time |
|---|---|---|
| `bikeAgeLabel`, four returns, bare numbers, no test | FAIL: detekt 4, crap 1, mutants 10 | 472 s, first build |
| `isVintage` with its test | OK, 3 of 3 mutants killed | 55 s |
| the same, edited, with `--fast` | OK | 27 s |

Not validated: a Mac, and a live Claude Code session (the hook was fed
simulated events). BikeManagerKmp's `.gitignore` hides `scripts/` and
`.claude/`, so the installed files stay local to that clone; `install` says so.
