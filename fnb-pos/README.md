# fnb POS（餐饮平板）

平板 = 脚手架 + 平板页面 + 平板特殊业务。规则、网络、打印、基础组件都来自 Pocket 仓库的 `scaffold/`，这里不复制，也不改它。

## 第一次编译

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
tools/fetch-scaffold.sh          # 从本机的 Pocket 仓库取固定版本；仓库在别处时把路径当参数传
./gradlew :app:assembleDebug
```

- 脚手架版本写在 `scaffold.version`。换版本：改这个文件，再执行一次脚本。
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

## 目录

| 目录 | 放什么 |
|---|---|
| `app/` | 启动、装能力包、平板接线 |
| `ui/` | 平板页面，每块一个包 |
| `ui/…/kit/` | 平板公用件：左右两栏、抽屉里的常用块、清单卡、原因、日期切换、读取状态。先找脚手架有没有，没有再看这里；同样的写法出现两处以上才放进来 |
| `ui/…/dine/` | 餐饮。根目录只放导航、接线和共用文字，页面分在 `floor` 桌台、`menu` 点菜、`check` 账单与优惠、`regroup` 并台拆单赠送、`takeout` 外带与先付、`kitchen` 厨房与沽清、`queue` 候位、`returns` 退菜、`notices` 提醒、`setup` 设定、`records` 纪录 |
| `special/` | 只有平板用的：平面图、厨房屏、操作栏、客显、局域网。还没建，做到时再加 |

临时的几处，脚手架补上后删掉：`app/…/device/`（设备号与绑定门店，A8）、`print_host_strings.xml`（把「手機」改成「平板」）、`ui/sale/` 里的 `PadPayments`、`ScanCollect`、`QrCollect`、`QrMemo`、`OwnBill`、`LeftCodes`，`ui/shift/` 里的 `ShiftClosing`、`LostReport`（交班没收到回应时补报表），`ui/order/CarriedRefunds.kt`（把旧版记着的不明退款搬进脚手架，所有平板都升级后可删），`ui/dine/DineWords`（把写死的繁体换成四种语言）、`ui/dine/returns/ClosedTables`（退菜清单补桌号）。2026-12-30 按 `8b85be65d` 逐个核对过，都还不能删，各缺什么见 05 清单第二节。`ui/print/ReceiptHeader.kt` 要留：每家店各记各的抬头、页脚、统编，换店时写进脚手架的打印设定。

`ui/session/SessionFlow` 决定现在是哪一页（启动、登录、选店、换人、店内），新的流转加在那里，不要在页面里自己跳。

收款的状态都在 `ui/sale/CheckoutDesk`，全应用一份，页面只照它画：转屏、离开再回来都接着收。餐饮账单也从那里接进来。

## 检查

```bash
./gradlew :app:testDebugUnitTest :ui:testDebugUnitTest    # 画面存在 app/build/screens
python3 .scaffold/*/tools/size_check.py --strict app/src ui/src
```

要在模拟器上接自己电脑的假服务端：`-PapiBaseUrl=http://localhost:端口`，再执行 `adb reverse`。只有调试包、只有 localhost 能用明文。

测试里等画面以外的事用 `await`，不要直接用 `waitUntil`：它不推动主线程，会偶尔等到超时。`PaperServer` 是假的网口打印机，走真的 TCP；`FakeTill` 是假的收款服务端，可以让它断线；`FakeDrawer` 是假的班次和日结服务端。收款测试结束要调 `forgetSales()`，不然没结果的收款会留给下一个测试。

餐饮单收到钱一定要写回餐饮，由 `ui/dine/DineTill` 接，`DineHandoffTest` 守着；改收款或登出流程后要看它过不过。先付后吃的店用 `PrepayTestApp` 测。

连真后端联调：后端要用自己起的一套，不要连共用的。假支付不会自己推送，要另外发签过名的推送，收款码才会立刻完成。交易库连接池要开到 20，不然桌子一多就卡 30 秒，原因见 01「第 5–8 批做完与联调」。

尺寸：类型不超过 200 行，方法不超过 40 行。文案四种语言都要有，缺省是繁体。
