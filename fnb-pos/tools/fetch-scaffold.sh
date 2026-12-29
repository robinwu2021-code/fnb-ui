#!/bin/bash
# 取一份固定版本的脚手架到 .scaffold/（不进 git）。版本写在 scaffold.version。
# 用法：tools/fetch-scaffold.sh [Pocket 仓库路径]
# 只读 Pocket 仓库的提交，不改它，也不碰它的工作目录。
set -euo pipefail
cd "$(dirname "$0")/.."
rev=$(tr -d '[:space:]' < scaffold.version)
repo=${1:-${POCKET_REPO:-../../../ai/pocket}}
dest=.scaffold/$rev
if [ -d "$dest" ]; then echo "已有 $dest"; exit 0; fi
git -C "$repo" cat-file -e "$rev^{commit}" 2>/dev/null || { echo "在 $repo 找不到提交 $rev；先在那里 git fetch" >&2; exit 1; }
tmp=$(mktemp -d .scaffold-tmp.XXXXXX)
trap 'rm -rf "$tmp"' EXIT
git -C "$repo" archive "$rev" scaffold | tar -x -C "$tmp" --strip-components=1
# SDK 路径沿用本工程的设定；没有就靠 ANDROID_HOME
if [ -f local.properties ]; then grep '^sdk.dir=' local.properties > "$tmp/local.properties" || true; fi
mkdir -p .scaffold
mv "$tmp" "$dest"
echo "脚手架已放到 $dest"
