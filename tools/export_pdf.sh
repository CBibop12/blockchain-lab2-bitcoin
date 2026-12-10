#!/usr/bin/env bash
# Експорт звіту DOCX у PDF через Pages (macOS).
set -euo pipefail
cd "$(dirname "$0")/.."
DOCX="$PWD/report/Звіт_ЛР2.docx"
PDF="$PWD/report/Звіт_ЛР2.pdf"
osascript <<APPLESCRIPT
tell application "Pages"
  set d to open POSIX file "$DOCX"
  delay 5
  export d to POSIX file "$PDF" as PDF
  close d saving no
end tell
APPLESCRIPT
echo "PDF збережено: report/Звіт_ЛР2.pdf"
