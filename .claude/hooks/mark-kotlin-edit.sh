#!/usr/bin/env bash
# PostToolUse (Edit|Write): đánh dấu "có sửa Kotlin" để hook Stop chạy unit test một lần cuối lượt.
input=$(cat)
file=$(printf '%s' "$input" | node -e '
let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{
  try{const j=JSON.parse(s);process.stdout.write((j.tool_input&&j.tool_input.file_path)||"");}catch(e){}
});')
case "$file" in
  *.kt|*.kts) touch "${CLAUDE_PROJECT_DIR:-.}/.claude/.kotlin-dirty" ;;
esac
exit 0
