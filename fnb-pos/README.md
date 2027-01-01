# fnb POS（餐饮平板）

平板 = 脚手架 + 平板页面 + 平板特殊业务。规则、网络、打印、基础组件都来自 Pocket 仓库的 `scaffold/`，这里不复制，也不改它。

## 第一次编译

要有 JDK 21、Android SDK、python3，和本机的一份 Pocket 仓库（只读它的提交，不改它）。

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
tools/fetch-scaffold.sh /路径/pocket    # 取固定版本的脚手架和检查脚本，放到 .scaffold/（不进 git）
./gradlew :app:assembleDebug
```

- Pocket 仓库放在本仓库旁边（和 `fnb-ui` 同一层、目录名 `pocket`）时不用传路径；也可以设环境变量 `POCKET_REPO`。找不到时脚本会列出它试过哪里。
- 脚手架版本写在 `scaffold.version`。换版本：改这个文件，再执行一次脚本。检查脚本缺省跟同一个版本，另外固定的写在 `tools/pocket-tools.txt`。
- 在 git worktree 里干活：`local.properties` 和 `.scaffold/` 都不进 git，每个 worktree 自己备一份——从主目录复制 `local.properties`，再执行一次 `tools/fetch-scaffold.sh`。不要用符号链接共用 `.scaffold/`，几处同时编译会互相踩。
- 要连自己正在改的脚手架，在 `local.properties` 写 `scaffold.dir=/绝对路径/scaffold`。
- 调试包缺省连测试环境；正式包必须带 `-PapiBaseUrl=https://…`，没带就显示「服務暫不可用」。

## 示范模式

不想连后端、只看画面和流程时，打示范包：

```bash
./gradlew :app:installDebug -PposDemo=true
```

- 全是假资料、不连后端，画面上方一直标「示範資料」；另装成一个应用（`.demo`），不碰真登录的资料。
- 打印机是模拟的；只有「廚房列印主機」里加的打印机会真的连网路。
- 扫顾客付款码只有这里有，正式接口要刷卡机，没接刷卡机的正式包不显示。扫码可以用 `adb shell am broadcast -a ai.neargo.pos.debug.SCAN --es code 281234567890123456`，结尾 `0000` 是付款失败。显示收款码 15 秒后当作顾客付了。
- 打开就在店里。登出会换下一位：店长 → 收银员，用来看不同权限。班次只在内存里，重开应用就没了。
- 只有调试包能开。假资料在 `app/src/debug/…/DemoMode.kt`，正式包对应的是空的。

**组件页** 调试包里另有一页，把 `ui/kit` 的骨架、小件和 `ui/kit/biz` 的业务件每种样子摆出来，一种一格，带名字。应用里没有入口，用 adb 打开（示范包斜线前面的包名多一段 `.demo`）：

```bash
adb shell am start -n ai.neargo.pos.fnb/ai.neargo.pos.fnb.KitGalleryActivity
```

内容在 `ui/src/debug/…/kit/gallery/`，资料是写死的。加了新的样子就在那里补一格；`KitGalleryTest` 会把每一屏存成 `kit-*.png`。

## 目录

| 目录 | 放什么 |
|---|---|
| `app/` | 启动、装能力包、平板接线 |
| `ui/` | 平板页面，每块一个包 |
| `ui/…/kit/` | 平板公用件：左右两栏、抽屉里的常用块、清单卡、原因、日期切换、读取状态。先找脚手架有没有，没有再看这里；同样的写法出现两处以上才放进来 |
| `ui/…/dine/` | 餐饮。根目录只放导航、接线和共用文字，页面分在 `floor` 桌台、`menu` 点菜、`check` 账单与优惠、`regroup` 并台拆单赠送、`takeout` 外带与先付、`kitchen` 厨房与沽清、`queue` 候位、`returns` 退菜、`notices` 提醒、`setup` 设定、`records` 纪录 |
| `special/` | 只有平板用的：平面图、厨房屏、操作栏、客显、局域网。还没建，做到时再加 |

临时的几处，脚手架补上后删掉：`app/…/device/`（设备号与绑定门店，A8）、`print_host_strings.xml`（把「手機」改成「平板」）、`ui/sale/` 里的 `PadPayments`、`ScanCollect`、`QrCollect`、`QrMemo`、`OwnBill`、`LeftCodes`，`ui/shift/` 里的 `ShiftClosing`、`LostReport`（交班没收到回应时补报表），`ui/order/CarriedRefunds.kt`（把旧版记着的不明退款搬进脚手架，所有平板都升级后可删），`ui/kit/biz/DineWords`（把写死的繁体换成四种语言）、`ui/dine/returns/ClosedTables`（退菜清单补桌号）。2026-12-30 按 `8b85be65d` 逐个核对过，都还不能删，各缺什么见 05 清单第二节。`ui/print/ReceiptHeader.kt`（每家店各记各的抬头、页脚、统编，换店时写进脚手架的打印设定）也是临时的，现在不能删：Pocket 的同一段 `ReceiptHeaderSync` 还在它自己的应用里，脚手架到 `55c2dabda` 都没收；收进去后删。

`ui/session/SessionFlow` 决定现在是哪一页（启动、登录、选店、换人、店内），新的流转加在那里，不要在页面里自己跳。

收款的状态都在 `ui/sale/CheckoutDesk`，全应用一份，页面只照它画：转屏、离开再回来都接着收。餐饮账单也从那里接进来。

## 检查

```bash
tools/check.py                                                           # 静态检查，几秒钟
./gradlew :app:testDebugUnitTest :ui:testDebugUnitTest --max-workers=3   # 240 项；画面存在 app/build/screens
tools/screens.sh check                                                   # 画面和基准截图比
```

**静态检查** `tools/check.py` 一条命令跑七样，有新增的违规就退出码 1：

| 检查 | 查什么 | 现有的怎么算 |
|---|---|---|
| 尺寸 | 类型不超过 200 行，方法不超过 40 行 | 没有基线，超标就失败 |
| 行宽 | 一行不超过 140 个字符（`app/src`、`ui/src` 的 `.kt`，测试也算；`import`、`package` 行不算） | 基线 `tools/baseline/width.tsv` |
| 写死尺寸 | 页面里不直接写 `数字.dp`（`ui/src/main` 的 `.kt`，`ui/kit/` 除外），规则见下 | 基线 `dp.tsv`，现有 72 处、37 个文件 |
| 代码规则 | Pocket 的 `check_rules.py`：自建长期协程范围、`runCatching`、页面自建控制器、自建 `Json` 等 | 基线 `rules.tsv` |
| 页面组件 | Pocket 的 `check_page_components.py`：页面只能用清单里的组件，不写死颜色、字号 | 基线 `pages.tsv` |
| 文案键 | Pocket 的 `check_string_keys.py`：取字的键、预设句子、参数个数和资源对得上 | 基线 `strings.tsv` |
| 同名 | Pocket 的 `check_scaffold_duplicates.py`：不能和脚手架同包同名 | 没有基线，要求为零 |

- 基线按「规则 + 文件」记数量，只挡新增：哪个文件比基线多就失败，比基线少只提醒。清掉一批后执行 `tools/check.py --write` 重记，基线只许变少。
- 搬文件、拆文件时新文件会「比基线多」。先用 `tools/check.py --totals`（只比每条规则的总数）确认没有多，再 `--write` 重记，评审时看基线的改动。
- `tools/check.py --list 结-12` 列出某条规则的每一处；不带规则名就全列。
- 写死尺寸怎么算：数字后面直接接 `.dp` 的每一处都算（`12.dp`、`1.5.dp`，一行两个算两处），页面里自己起名字的常数（`private val W = 320.dp`）也算。不算的：`0.dp`（是「没有」）、`1.dp`（发丝线：分隔线、细边框）、注释里的、经变数来的（`n.dp`）、设计系统给的（`PosDims.gap`）、`ui/kit/`（公用件给尺寸起名字是它的事）、测试和调试目录、`app/`。新页面要用尺寸，先找 `PosDims`、`CardPadding`，没有合适的就在 `kit/` 里起个名字。现有的 72 处只是记下来，还没改。规则写在 `tools/check_dp.py` 开头。
- 文案键基线里的 7 条是 `print_host_strings.xml` 有意盖掉脚手架的句子（「手機」改成「平板」），脚手架改好后跟那个文件一起删。
- Pocket 的四个脚本只认它自己的目录，`tools/check_pocket.py` 在外面包了一层，脚本本身不改。套不上的只有一处：页面检查里的「`@PosPage` 编号要登记」，平板还没有登记表，等做页面总表时再接。

**截图比对** 测试里的 `shot("名字")` 把画面存成图（对话框是另一个窗口，用 `shotDialog("名字")` 单独存），`tools/screens.sh` 拿它和基准图比，用来证明「画面没变」：

```bash
# 改代码之前：存一份基准
./gradlew :app:testDebugUnitTest --max-workers=3 && tools/screens.sh accept
# 改完以后：比
./gradlew :app:testDebugUnitTest --max-workers=3 && tools/screens.sh check
```

- 有差异时列出是哪几张、差多少像素、在哪个范围，差异图放在 `app/build/screen-diffs/`（三格并排：基准、新图、标红的差异）。确认是有意的改动后再 `accept`，并在评审里列出变了哪几张。
- 基准图在 `screens/baseline/`，190 张约 30MB，现在不进 git，各人在改之前自己存。
- 有些画面两遍测试之间本来就不一样：画面上有现在的时间、经过的分钟数、随机的追踪号和端口，少数几张截图时资料还没读完。这些地方记在 `screens/unstable.txt`（进 git），比对时那几行不看。画面的版面改了以后这些行会挪位置：`accept` 之后不改代码、隔几分钟再跑一遍测试，执行 `tools/screens.sh learn` 把新的位置记进去，旧的条目删掉。
- 要比的是完整的一遍测试。只跑一部分、或有测试失败时会报「少了」。每次跑测试都会先清掉 `app/build/screens`。
- 时间没法在测试里定住：脚手架约有 45 行、平板有 6 行直接取系统时间，没走 `TimeSource`。所以基准图过了当天就可能在日期上对不上，只适合「改之前存、改之后比」，不适合长期放着。

要在模拟器上接自己电脑的假服务端：`-PapiBaseUrl=http://localhost:端口`，再执行 `adb reverse`。只有调试包、只有 localhost 能用明文。

测试里等画面以外的事用 `await`，不要直接用 `waitUntil`：它不推动主线程，会偶尔等到超时。`PaperServer` 是假的网口打印机，走真的 TCP；`FakeTill` 是假的收款服务端，可以让它断线；`FakeDrawer` 是假的班次和日结服务端。收款测试结束要调 `forgetSales()`，不然没结果的收款会留给下一个测试。

餐饮单收到钱一定要写回餐饮，由 `ui/dine/DineTill` 接，`DineHandoffTest` 守着；改收款或登出流程后要看它过不过。先付后吃的店用 `PrepayTestApp` 测。

连真后端联调：后端要用自己起的一套，不要连共用的。假支付不会自己推送，要另外发签过名的推送，收款码才会立刻完成。交易库连接池要开到 20，不然桌子一多就卡 30 秒，原因见 01「第 5–8 批做完与联调」。

尺寸：类型不超过 200 行，方法不超过 40 行。文案四种语言都要有，缺省是繁体。
