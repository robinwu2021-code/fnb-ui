#!/bin/bash
# 取一份固定版本的脚手架到 .scaffold/（不进 git），连同 Pocket 仓库里的检查脚本。
# 脚手架的版本写在 scaffold.version；检查脚本缺省同一个版本，另外固定的写在 tools/pocket-tools.txt。
# 用法：tools/fetch-scaffold.sh [Pocket 仓库路径]
#       没给路径就看环境变量 POCKET_REPO，再没有就在本仓库旁边找。
# 只读 Pocket 仓库的提交，不改它，也不碰它的工作目录。
set -euo pipefail
cd "$(dirname "$0")/.."
rev=$(tr -d '[:space:]' < scaffold.version)
dest=.scaffold/$rev
tools=.scaffold/pocket-tools
scripts="check_rules.py check_page_components.py check_scaffold_duplicates.py check_string_keys.py"

# 这个脚本要取哪个提交
rev_of() { awk -v n="$1" -v d="$rev" '$1 == n { r = $2 } END { print (r ? r : d) }' tools/pocket-tools.txt; }

# 本仓库的主目录：在 worktree 里也回到主目录那一份，Pocket 仓库是放在它旁边的
home() {
    local common
    common=$(git rev-parse --git-common-dir 2>/dev/null) || { (cd .. && pwd); return; }
    (cd "$common/.." && pwd)
}

repo=
find_repo() {
    [ -n "$repo" ] && return
    local given=${1:-${POCKET_REPO:-}} top tried=
    top=$(home)
    if [ -n "$given" ]; then
        git -C "$given" rev-parse --git-dir >/dev/null 2>&1 || { echo "$given 不是 git 仓库。要传的是 Pocket 仓库的根目录（里面有 scaffold/ 和 android/）" >&2; exit 1; }
        repo=$given; return
    fi
    for c in "$top/../pocket" "$top/../../ai/pocket"; do
        tried="$tried\n  $c"
        if git -C "$c" rev-parse --git-dir >/dev/null 2>&1; then repo=$c; return; fi
    done
    {
        echo "找不到 Pocket 仓库。试过："; printf '%b\n' "${tried#\\n}"
        echo "把它的路径当参数传：tools/fetch-scaffold.sh /路径/pocket"
        echo "或设环境变量：POCKET_REPO=/路径/pocket tools/fetch-scaffold.sh"
    } >&2
    exit 1
}

has_commit() {
    git -C "$repo" cat-file -e "$1^{commit}" 2>/dev/null || { echo "在 $repo 找不到提交 $1；先在那里 git fetch" >&2; exit 1; }
}

if [ -d "$dest" ]; then
    echo "已有 $dest"
else
    find_repo "${1:-}"; has_commit "$rev"
    tmp=$(mktemp -d .scaffold-tmp.XXXXXX)
    trap 'rm -rf "$tmp"' EXIT
    git -C "$repo" archive "$rev" scaffold | tar -x -C "$tmp" --strip-components=1
    # SDK 路径沿用本工程的设定；没有就靠 ANDROID_HOME
    if [ -f local.properties ]; then grep '^sdk.dir=' local.properties > "$tmp/local.properties" || true; fi
    mkdir -p .scaffold
    mv "$tmp" "$dest"
    trap - EXIT
    echo "脚手架已放到 $dest"
fi

# 检查脚本：tools/check.py 用。一个提交一个目录，换版本时旧的留着不碍事
for name in $scripts; do
    r=$(rev_of "$name")
    out=$tools/$r/$name
    [ -f "$out" ] && continue
    find_repo "${1:-}"; has_commit "$r"
    mkdir -p "$tools/$r"
    git -C "$repo" show "$r:android/tools/$name" > "$out.tmp" 2>/dev/null || { rm -f "$out.tmp"; echo "提交 $r 里没有 android/tools/$name；在 tools/pocket-tools.txt 给它写一个有这个脚本的提交" >&2; exit 1; }
    mv "$out.tmp" "$out"
    echo "检查脚本已放到 $out"
done
