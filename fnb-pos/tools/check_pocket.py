"""把 Pocket 仓库的四个检查脚本用到平板上。脚本一个字不改，只在外面包一层。由 check.py 调用。

脚本从哪来：tools/fetch-scaffold.sh 按固定的提交取到 .scaffold/pocket-tools/<提交>/。
缺省和脚手架同一个提交；另外固定的写在 tools/pocket-tools.txt。

怎么套上平板：
  check_rules.py、check_page_components.py
      这两个靠自己所在的位置找 android/ 和 scaffold/，没有参数能指到别处。
      所以每次在 build/checks/ 下临时摆一份同样形状的目录：android/ 放平板的 app、ui（只复制 .kt 和 build.gradle.kts），
      scaffold 指向脚手架副本，脚本复制到 android/tools/ 再载入。跑完就删。
      扫出来的只留平板自己的：脚手架的违规归 Pocket 管。跨模块重复的函数，平板这一头有份才算。
      页面检查原本扫 feature/ 和 app/src/main；平板的页面在 ui/，改成扫 ui/src/main 和 app/src/main。
      check_rules.py 的 scan() 已经带上页面检查的规则（规则名以「页面：」开头），不用另外跑一遍。
  check_string_keys.py
      scan() 可以给目录。给「脚手架 + 平板」扫一遍，再只给脚手架扫一遍，前一遍多出来的才是平板的。
  check_scaffold_duplicates.py
      types() 可以给目录，平板的 app、ui 和脚手架直接比。

套不上的一处：页面检查里的「页面与功能索引」（@PosPage 的编号要在 PocketPages.kt 登记）。
平板没有这张登记表，也还没用 @PosPage，要等 R2 做页面总表。这里关掉，不硬套。
例外表（rule-exceptions.tsv、route-guard-exceptions.txt）是 Pocket 自己的，平板不带；平板的现状全记在基线里。
"""
import importlib.util
import os
import shutil
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODULES = ("app", "ui")
MINE = "android/"  # 临时目录里平板放在这个名字下；回报时去掉，位置都是相对 fnb-pos 的


def scaffold_dir() -> Path:
    """和 settings.gradle.kts 同一个找法：local.properties 的 scaffold.dir，没写就用固定的副本。"""
    local = ROOT / "local.properties"
    if local.exists():
        for line in local.read_text(encoding="utf-8").splitlines():
            if line.startswith("scaffold.dir="):
                return Path(line.split("=", 1)[1].strip())
    d = ROOT / ".scaffold" / (ROOT / "scaffold.version").read_text().strip()
    if not d.exists():
        sys.exit(f"找不到脚手架 {d.relative_to(ROOT)}。先执行 tools/fetch-scaffold.sh [Pocket 仓库路径]")
    return d


def script(name: str) -> Path:
    """固定提交的那一份脚本。"""
    rev = (ROOT / "scaffold.version").read_text().strip()
    for line in (ROOT / "tools/pocket-tools.txt").read_text(encoding="utf-8").splitlines():
        cols = line.split()
        if len(cols) == 2 and cols[0] == name:
            rev = cols[1]
    f = ROOT / ".scaffold/pocket-tools" / rev / name
    if not f.exists():
        sys.exit(f"找不到检查脚本 {f.relative_to(ROOT)}。先执行 tools/fetch-scaffold.sh [Pocket 仓库路径]")
    return f


def load(path: Path):
    spec = importlib.util.spec_from_file_location(path.stem, path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def copy_sources(module: str, dest: Path):
    """只带检查要看的：.kt 和 build.gradle.kts。构建产物和隐藏目录不带。"""
    for here, dirs, files in os.walk(ROOT / module):
        dirs[:] = [d for d in dirs if d != "build" and not d.startswith(".")]
        for name in files:
            if name.endswith(".kt") or name == "build.gradle.kts":
                to = dest / Path(here).relative_to(ROOT) / name
                to.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(Path(here) / name, to)


def rule_hits():
    """代码规则和页面组件：[(规则, 位置键, 文件:行, 那一行)]，只有平板自己的。"""
    (ROOT / "build/checks").mkdir(parents=True, exist_ok=True)
    repo = Path(tempfile.mkdtemp(dir=ROOT / "build/checks"))
    try:
        tools = repo / "android/tools"
        tools.mkdir(parents=True)
        for name in ("check_rules.py", "check_page_components.py"):
            shutil.copyfile(script(name), tools / name)
        for m in MODULES:
            copy_sources(m, repo / "android")
        os.symlink(scaffold_dir(), repo / "scaffold", target_is_directory=True)
        rules = load(tools / "check_rules.py")
        rules.pages.SCAN = [repo / "android" / m / "src/main" for m in reversed(MODULES)]
        rules.pages.index_problems = lambda: ([], 0, 0)
        hits, _ = rules.scan()
    finally:
        shutil.rmtree(repo, ignore_errors=True)
    cut = len(MINE)
    return [(r, k[cut:] if k.startswith(MINE) else k, w[cut:], t) for r, k, w, t in hits if w.startswith(MINE)]


def string_hits():
    """文案键：[(规则, 位置键, 文件:行, 键和说明)]。位置键是「文件#键」；各语言之间对不上的，文件那一栏是语言目录。"""
    mod = load(script("check_string_keys.py"))
    scaffold = str(scaffold_dir())
    # 资源同名时后读的盖掉先读的。应用的资源盖过库的，所以脚手架放前面、app 放最后
    roots = [scaffold] + [str(ROOT / m) for m in reversed(MODULES)]
    theirs = set(mod.scan([scaffold]))
    top = os.path.normpath(os.path.join(mod.HERE, "..", ".."))  # 脚本回报的路径相对这里
    out = []
    for hit in mod.scan(roots):
        if hit in theirs:
            continue
        rule, rel, line, key, note = hit
        if line:
            rel = where(Path(os.path.normpath(os.path.join(top, rel))))
        out.append((f"文案：{rule}", f"{rel}#{key}", f"{rel}:{line}" if line else rel, f"{key}　{note}"))
    return out


def duplicate_hits():
    """和脚手架同包同名：[(规则, 位置键, 平板的文件, 脚手架的文件)]。位置键是带包名的声明。"""
    mod = load(script("check_scaffold_duplicates.py"))
    scaffold = scaffold_dir()
    mine = {}
    for m in MODULES:
        mine.update(mod.types(ROOT / m))
    base = mod.types(scaffold)
    return [("同名：和脚手架同包同名", name, where(mine[name]), f"脚手架的 {base[name].relative_to(scaffold).as_posix()}")
            for name in sorted(mine.keys() & base.keys())]


def where(f: Path) -> str:
    """相对 fnb-pos 的路径；脚手架里的文件写成 scaffold/…，不带版本号，换版本时基线不用动。"""
    scaffold = scaffold_dir()
    if scaffold in f.parents:
        return "scaffold/" + f.relative_to(scaffold).as_posix()
    return f.relative_to(ROOT).as_posix()
