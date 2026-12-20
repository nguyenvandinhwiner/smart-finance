#!/usr/bin/env bash
# Stop: nếu lượt này có sửa file .kt/.kts thì chạy testDebugUnitTest.
# Fail -> exit 2: Claude không được dừng, nhận tóm tắt lỗi để sửa tiếp.
root="${CLAUDE_PROJECT_DIR:-.}"
flag="$root/.claude/.kotlin-dirty"
[ -f "$flag" ] || exit 0
rm -f "$flag"

cd "$root" || exit 0
export JAVA_HOME="C:/Android/jdk-17"
export JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"

log=$(mktemp)
if ./gradlew testDebugUnitTest --console=plain >"$log" 2>&1; then
  rm -f "$log"
  echo '{"systemMessage":"Hook: testDebugUnitTest PASS"}'
  exit 0
fi

{
  echo "Hook: testDebugUnitTest FAILED sau khi sửa Kotlin. Sửa lỗi rồi mới báo xong."
  echo "--- Lỗi biên dịch / test hỏng ---"
  grep -E '^e: |FAILED|Exception|expected:|What went wrong' "$log" | head -40
  echo "--- Cuối log ---"
  tail -15 "$log"
} >&2
rm -f "$log"
exit 2
