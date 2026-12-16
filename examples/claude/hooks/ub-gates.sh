#!/usr/bin/env bash
# Claude Code hook for ub-mode-kotlin. Copy to .claude/hooks/ub-gates.sh and
# register it with examples/claude/settings.json.
#
#  PostToolUse (Edit|Write|MultiEdit on a .kt/.kts file):
#      scripts/gates --fast   detekt, tests + Kover, crap, cpd, dry
#  Stop (Claude is about to end its turn with Kotlin changes in the tree):
#      scripts/gates          the same plus pitest + mutants
#
# A failing gate exits 2: Claude Code feeds stderr back to Claude, which must
# fix the code before going on (PostToolUse) or before finishing (Stop).
# A Stop block is retried at most UB_STOP_RETRIES times per session (default 3),
# so a gate Claude cannot satisfy hands control back to you instead of looping.
#
# Environment: UB_MODE_HOME (default $CLAUDE_PROJECT_DIR/tools/ub-mode-kotlin; a relative
# path is taken from the project directory, since settings.json "env" is not expanded),
# and the UB_* variables of scripts/gates (UB_MODULE, UB_VARIANT, ...),
# e.g. in .claude/settings.json "env": {"UB_MODULE": ":shared", "UB_VARIANT": "Debug"}.
set -uo pipefail

INPUT="$(cat)"
field() {  # field a.b -> value of {"a": {"b": ...}} in the hook input, or empty
  python3 -c '
import json, sys
value = json.load(sys.stdin)
for key in sys.argv[1].split("."):
    value = value.get(key, "") if isinstance(value, dict) else ""
print(value if isinstance(value, (str, int)) else "")' "$1" <<< "$INPUT" 2>/dev/null
}
EVENT="$(field hook_event_name)"
PROJECT="${CLAUDE_PROJECT_DIR:-$(pwd)}"
HOME_DIR="${UB_MODE_HOME:-tools/ub-mode-kotlin}"
[[ "$HOME_DIR" == /* ]] || HOME_DIR="$PROJECT/$HOME_DIR"
GATES="$HOME_DIR/scripts/gates"
cd "$PROJECT" || exit 0

case "$EVENT" in
  PostToolUse)
    FILE="$(field tool_input.file_path)"
    [[ "$FILE" == *.kt || "$FILE" == *.kts ]] || exit 0
    MODE=(--fast)
    ;;
  Stop|SubagentStop)
    git status --porcelain -- '*.kt' '*.kts' | grep -q . || exit 0
    SESSION="$(field session_id)"
    COUNT_FILE="${TMPDIR:-/tmp}/ub-gates-stop-${SESSION:-default}"
    COUNT="$(cat "$COUNT_FILE" 2>/dev/null || echo 0)"
    if (( COUNT >= ${UB_STOP_RETRIES:-3} )); then
      echo "ub-gates: still failing after $COUNT attempts; handing back to the user." >&2
      exit 0
    fi
    MODE=()
    ;;
  *) exit 0 ;;
esac

if OUTPUT="$("$GATES" "${MODE[@]}" 2>&1)"; then
  [[ -n "${COUNT_FILE:-}" ]] && rm -f "$COUNT_FILE"
  exit 0
fi
[[ -n "${COUNT_FILE:-}" ]] && echo $((COUNT + 1)) > "$COUNT_FILE"
{
  echo "ub-mode gates failed. Fix the code (split, test, deduplicate, kill mutants), do not weaken the gate."
  # Keep the report short for the context window: the verdict lines and what they list.
  grep -vE '^::|^Picked up|^\s*$|PIT >> INFO|^> |^>> |^-{20,}|^={20,}' <<< "$OUTPUT" | tail -n 80
} >&2
exit 2
