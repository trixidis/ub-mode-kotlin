# ub Garage: the Android test app

A small but real Android application (Compose, ViewModel, StateFlow) wired to
every ub-mode-kotlin gate. Use it to see the gates work, to try a change the
way an agent would, and to check that the gates still catch what they should
after you touch `scripts/` or a Gradle snippet.

The app tracks bike maintenance: type the distance of a ride, see which parts
(chain, brake pads, tyres) are OK, due SOON or OVERDUE, and mark a part as
serviced.

```text
app/src/main/kotlin/dev/ubmode/garage/
  domain/        Km, parseDistance, Part, Wear, Urgency, Garage   (pure Kotlin, gated)
  presentation/  GarageViewModel, GarageUiState                     (gated)
  ui/            MainActivity, GarageScreen                         (humble Compose views,
                                                                     excluded from Kover)
```

## Run it

Needs JDK 17+, an Android SDK with platform 37 (`sdk.dir` in `local.properties`
or `ANDROID_HOME`), Python 3.

```bash
cd examples/android-app
./gradlew :app:assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug             # on a device or emulator

export UB_MODULE=:app UB_VARIANT=Debug
../../scripts/gates --fast              # detekt, tests + Kover, crap, cpd, dry
../../scripts/gates                     # + pitest, mutants
```

Expected on a clean checkout: `ub-gates: OK` (crap 0 of 32, dry 0 pairs,
48 of 48 mutants killed).

## Break it on purpose: `scenarios/`

Each directory under `scenarios/` drops files into the app, runs the full
gates and checks that **exactly** the gates listed in its `expect` file fail,
then removes the files.

```bash
scenarios/run                       # green baseline + every scenario (~10 min)
scenarios/run mutant-survivor       # baseline + one scenario
scenarios/run --no-baseline dry-renamed-copy
```

| scenario | what is injected | gates that must fail |
|---|---|---|
| `crap-complex-untested` | `gearAdvice`, 7 paths, no test (CRAP 56) | crap, mutants |
| `dry-renamed-copy` | `overdueNames` / `soonNames`, same shape, renamed locals, tested | dry |
| `cpd-exact-copy` | two identical 13-item checklists (properties, not functions) | cpd |
| `mutant-survivor` | `isRideable`, covered, but the false case is never asserted | mutants |
| `uncovered-code` | `trackedParts`, one line, never called nor tested | mutants |
| `failing-test` | a red test | tests+kover, pitest |
| `detekt-magic-number` | a tested `isLongRide` comparing with a bare `100` | detekt |

Logs go to `build/scenarios/<name>.log`. To add a scenario, create
`scenarios/<name>/` with `about`, `expect` and the files under the same paths
as in the app (`app/src/main/...`, `app/src/test/...`).

## Try it with Claude Code

`.claude/settings.json` in this directory registers the ub-mode-kotlin hook
(`examples/claude/hooks/ub-gates.sh`) for this app. Start Claude Code **from
this directory** and ask for a change, for example "add a feature that tells
me how many km until the next service, any part": after each edit of a
Kotlin file the hook runs `gates --fast`, and before Claude finishes it runs
the full gates. A failing gate comes back to Claude as a blocking message.
Install `SKILL.md` as a skill and invoke `/ub-mode-kotlin` to have Claude
follow the rest of the discipline.

## Found by the gates while writing this app

The first gate run failed on code written test-first, and each finding was
fixed in the code:

* `parseDistance` checked `isNotEmpty()` before `toIntOrNull()`, which
  already returns null for "": a surviving boundary mutant exposed the dead
  check.
* `GarageViewModel` wrapped each intent in an `update { }` lambda returning
  `Unit`; Pitest's "return null instead" mutants on those lambdas cannot be
  observed. Plain functions calling `publish()` removed them.
* `Garage.service` used `any { }`; its inlined stdlib body produced a mutant
  reported at `Garage.kt:42`, a line past the end of the file. `indexOfFirst`
  does the lookup once and leaves nothing unkillable.
* Detekt flagged the starter catalogue's literals (`MagicNumber`).
