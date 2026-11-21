#!/usr/bin/env bash
# PostToolUse: after editing a Kotlin file that embeds GLSL ES, compile and link every
# shader pair (same check as CI). Exit 2 sends the error back to Claude to fix it.
input=$(cat)
file=$(printf '%s' "$input" | jq -r '.tool_input.file_path // empty')
[[ "$file" == *.kt && -f "$file" ]] || exit 0
grep -q '#version 300 es' "$file" || exit 0
command -v glslangValidator >/dev/null || { echo "check-shaders: glslangValidator ausente (apt install glslang-tools); pulei a checagem." >&2; exit 0; }
root="${CLAUDE_PROJECT_DIR:-$(git -C "$(dirname "$file")" rev-parse --show-toplevel)}"
out=$(cd "$root" && python3 tools/shaders/check_shaders.py app/src/main/java 2>&1)
status=$?
if [ $status -ne 0 ]; then
  echo "Shaders quebrados depois de editar $(basename "$file"):" >&2
  printf '%s\n' "$out" | tail -25 >&2
  exit 2
fi
exit 0
