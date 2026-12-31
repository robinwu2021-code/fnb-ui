#!/bin/bash
# 截图比对：测试把画面存到 app/build/screens，这里拿它和基准图比，看画面变了没有。
# 用法（都要先跑完整的 ./gradlew :app:testDebugUnitTest）：
#   tools/screens.sh accept [--prune]   把这次存的画面当成基准。改代码之前做一次；确认过画面的改动之后再做一次
#   tools/screens.sh check              和基准比。不一样的列出来，差异图放 app/build/screen-diffs；有差异退出码 1
#   tools/screens.sh learn              代码没改、隔几分钟再跑一遍测试之后用：两遍之间会变的行记进 screens/unstable.txt
# 基准图在 screens/baseline/，不进 git（约 25MB）。screens/unstable.txt 是比对时不看的地方，进 git。
set -euo pipefail
cd "$(dirname "$0")/.."
fresh=app/build/screens
base=screens/baseline
list=screens/unstable.txt
diffs=app/build/screen-diffs

count() { find "$1" -maxdepth 1 -name '*.png' 2>/dev/null | wc -l | tr -d ' '; }

case "${1:-}" in
accept)
    [ "$(count $fresh)" -gt 0 ] || { echo "$fresh 里没有图。先跑 ./gradlew :app:testDebugUnitTest" >&2; exit 2; }
    gone=$(for f in "$base"/*.png; do [ -f "$f" ] && [ ! -f "$fresh/$(basename "$f")" ] && basename "$f" .png; done || true)
    if [ -n "$gone" ] && [ "${2:-}" != "--prune" ]; then
        echo "基准里有、这次没存的图：" >&2; echo "$gone" | sed 's/^/  /' >&2
        echo "多半是只跑了一部分测试，或有测试失败。确实不要这几张了，就执行 tools/screens.sh accept --prune" >&2
        exit 1
    fi
    rm -rf "$base"; mkdir -p "$base"
    cp "$fresh"/*.png "$base"/
    echo "基准换成这次的 $(count $base) 张，共 $(du -sh "$base" | cut -f1 | tr -d ' ')：$base"
    ;;
check) exec java tools/ScreenDiff.java check "$base" "$fresh" "$diffs" "$list" ;;
learn) exec java tools/ScreenDiff.java learn "$base" "$fresh" "$list" ;;
*) sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
esac
