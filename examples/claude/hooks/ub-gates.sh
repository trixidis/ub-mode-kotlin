#!/usr/bin/env bash
# Claude Code hook for ub-mode-kotlin. `install` copies it to
# .claude/hooks/ub-gates.sh and registers it (see examples/claude/settings.json).
#
#  SessionStart: remember the commit, the code and the gates' rules.
#  PostToolUse (Edit|Write|MultiEdit on a .kt/.kts file):
#      scripts/gates --fast   guards, detekt, tests + Kover, crap, cpd, dry
#  Stop (Claude is about to end its turn):
#      scripts/gates          the same plus pitest + mutants, when the code or the
#      rules differ from the session's start and from the last green run. Files are
#      compared, not Git's status: committed work is judged too.
#      The rules themselves must be the ones of the session's start (scripts/changes).
#
# Only the code changed since the session's start is judged. UB_SCOPE=all judges
# the whole module.
#
# A failing gate exits 2: Claude Code feeds stderr back to Claude, which must
# fix the code before going on (PostToolUse) or before finishing (Stop).
# A Stop blocks at most UB_STOP_RETRIES times (default 3), so a gate Claude
# cannot satisfy hands control back to you, with a message, instead of looping.
# Changed rules are yours to accept: a new session starts from the rules it finds.
#
# Environment: UB_MODE_HOME (default $CLAUDE_PROJECT_DIR/tools/ub-mode-kotlin; a relative
# path is taken from the project directory, since settings.json "env" is not expanded),
# and the UB_* variables of scripts/gates (UB_MODULE, UB_VARIANT, ...),
# e.g. in .claude/settings.json "env": {"UB_MODULE": ":shared", "UB_VARIANT": "Debug"}.
set -uo pipefail

INPUT="$(cat)"
PROJECT="${CLAUDE_PROJECT_DIR:-$(pwd)}"
cd "$PROJECT" || exit 1
export UB_MODE_HOME="${UB_MODE_HOME:-tools/ub-mode-kotlin}"
SCRIPTS="$UB_MODE_HOME/scripts"
# Exit 1 is shown to the user and does not block: nothing here is Claude's to fix.
[[ -f "$SCRIPTS/changes" ]] || { echo "ub-gates: NOT RUN, $PROJECT/$SCRIPTS not found" >&2; exit 1; }
python3 -c '' || { echo "ub-gates: NOT RUN, python3 does not run" >&2; exit 1; }

field() {  # field a.b -> value of {"a": {"b": ...}} in the hook input, or empty
  python3 -c '
import json, sys
value = json.load(sys.stdin)
for key in sys.argv[1].split("."):
    value = value.get(key, "") if isinstance(value, dict) else ""
sys.stdout.write(str(value) if isinstance(value, (str, int)) else "")' "$1" <<< "$INPUT" 2>/dev/null
}
tell_user() {  # shown in the Claude Code interface, without blocking
  python3 -c 'import json, sys; print(json.dumps({"systemMessage": sys.argv[1]}))' "$1"
}
judge() { OUTPUT="$(bash "$SCRIPTS/gates" ${SCOPE[@]+"${SCOPE[@]}"} "$@" 2>&1)"; }
report() {  # short, for the context window: the verdict lines and what they list
  echo "ub-mode gates failed. Fix the code (split, test, deduplicate, kill mutants), do not weaken the gate."
  grep -vE '^::|^Picked up|^[[:space:]]*$|PIT >> INFO|^> |^>> |^-{20,}|^={20,}' <<< "$OUTPUT" | tail -n 80
}

EVENT="$(field hook_event_name)"
case "$EVENT" in
  PostToolUse) FILE="$(field tool_input.file_path)"; [[ "$FILE" == *.kt || "$FILE" == *.kts ]] || exit 0 ;;
  SessionStart|Stop|SubagentStop) ;;
  *) exit 0 ;;
esac

STATE="$(git rev-parse --git-path ub-gates 2>/dev/null)" ||
  { echo "ub-gates: NOT RUN, $PROJECT is not a Git repository" >&2; exit 1; }
mkdir -p "$STATE"
SESSION="$(field session_id)"; SESSION="${SESSION:-default}"
START="$STATE/$SESSION.start.json"       # the session's starting point
NOW="$STATE/$SESSION.now.json"
SETTLED="$STATE/$SESSION.settled"        # fingerprint not to judge again in this session
COUNT_FILE="$STATE/$SESSION.count"
GREEN="$STATE/green"                     # fingerprint of the last green run, any session

if [[ "$EVENT" == SessionStart ]]; then
  [[ -f "$START" ]] && exit 0            # resumed or compacted: keep the first one
  find "$STATE" -type f -mtime +30 -delete 2>/dev/null
  python3 "$SCRIPTS/changes" snapshot > "$START" || { rm -f "$START"; exit 1; }
  # Uncommitted Kotlin left by an earlier session has not been accepted by anyone.
  if python3 "$SCRIPTS/changes" clean; then python3 "$SCRIPTS/changes" get "$START" fingerprint > "$SETTLED"; fi
  exit 0
fi

SCOPE=()
if [[ "${UB_SCOPE:-diff}" != all ]]; then
  SCOPE=(--diff)
  [[ -f "$START" ]] && SCOPE=(--diff "$(python3 "$SCRIPTS/changes" get "$START" head)")
fi

if [[ "$EVENT" == PostToolUse ]]; then
  judge --fast && exit 0
  report >&2
  exit 2
fi

python3 "$SCRIPTS/changes" snapshot > "$NOW" || exit 1
PRINT="$(python3 "$SCRIPTS/changes" get "$NOW" fingerprint)"
[[ "$PRINT" == "$(cat "$SETTLED" 2>/dev/null)" ]] && { rm -f "$COUNT_FILE"; exit 0; }

PROBLEM="" RULES="" VERDICT="ub-gates: OK"
if [[ -f "$START" ]] && ! RULES="$(python3 "$SCRIPTS/changes" rules "$START" "$NOW")"; then
  PROBLEM="The rules that judge the code changed during the session. Put them back; only the user changes them:
$(head -n 20 <<< "$RULES")"
fi
if [[ "$PRINT" != "$(cat "$GREEN" 2>/dev/null)" ]]; then
  if judge; then
    [[ -n "$PROBLEM" ]] || echo "$PRINT" > "$GREEN"
  else
    VERDICT="$(grep '^ub-gates: FAIL' <<< "$OUTPUT" || echo "ub-gates: FAIL")"
    PROBLEM+="${PROBLEM:+
}$(report)"
  fi
elif [[ -z "$PROBLEM" ]]; then
  rm -f "$COUNT_FILE"
  exit 0
fi

if [[ -z "$PROBLEM" ]]; then
  rm -f "$COUNT_FILE"
  echo "$PRINT" > "$SETTLED"
  tell_user "$VERDICT"
  exit 0
fi

COUNT="$(cat "$COUNT_FILE" 2>/dev/null || echo 0)"
if (( COUNT < ${UB_STOP_RETRIES:-3} )); then
  echo $((COUNT + 1)) > "$COUNT_FILE"
  echo "$PROBLEM" >&2
  exit 2
fi
rm -f "$COUNT_FILE"
echo "$PRINT" > "$SETTLED"
tell_user "$VERDICT. Claude did not solve this in $COUNT attempts, over to you.${RULES:+
The session changed the rules that judge it:
$(head -n 20 <<< "$RULES")}"
