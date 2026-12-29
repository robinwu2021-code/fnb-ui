# 新页面约定

三个会话各管一个目录，互不改对方的文件。外壳自动加载这三个目录，加页面不用改共用文件。

| 目录 | 范围（见 [02 业务组件清单](../../../docs/整合/02-业务组件清单.md) 第五节） | 前缀 |
|---|---|---|
| `front/` | A 堂食前台 | `front-` |
| `kitchen/` | B 厨房与餐饮设定 | `kitchen-` |
| `cashier/` | C 收银与运营 | `cashier-` |

每个目录里有一个 `*-sample` 示例页，可照抄；有真页面后把它删掉。

## 加一个页面

`index.mjs` 默认导出一个对象。页面多时每页一个文件，在这里汇总。

```js
import {btn,list,listRow} from '../../components/index.mjs';
const page={
  route:'front-queue',                    // 必须 front- 开头，小写加短横线
  title:['候位','Queue'],                  // [中, 英]
  entry:{place:'manage'},                 // 入口，见下；可写数组，可不写
  shell:'manage',                         // manage：系统管理左侧导航内；full：整页带返回
  render:ctx=>list([listRow({title:ctx.L('空','Empty')})]),
  actions:{'front-queue-add':(el,ctx)=>{ctx.toast('已取号','Added');ctx.render();}}
};
export default {id:'front',title:['堂食前台','Front of house'],css:['front.css'],pages:[page]};
```

其他可选字段：

- `head(ctx)`：标题右侧的按钮。
- `back`：`full` 页点返回去哪，默认 `manage`；写 `tables` 或 `order` 时顶部对应的导航会保持选中。
- `fill:true`：内容撑满高度，配 `splitView` 用。
- `enter(ctx)`、`leave(ctx)`：进、出页面时各调用一次。同一页只换参数时**不会**再调 `enter`，要在 `render` 里读 `ctx.params`。
- `inputs`、`forms`：输入和表单，见下。几页共用的处理函数写在目录的 `actions`、`inputs`、`forms` 里。

名字不合规的目录会被停用，控制台和 `pages.test.mjs` 会说明原因，其他目录照常。

## 事件

HTML 里写属性，不要自己绑事件。名字都要以 `<目录>-` 开头。

| 写在 HTML 上 | 处理函数 | 参数 |
|---|---|---|
| `data-action="front-x"` | `actions` | `(按钮, ctx)` |
| `data-input="front-x"` | `inputs` | `(值, ctx, 元素)`；勾选框的值是 true／false |
| `<form data-form="front-x">` | `forms` | `(字段对象, ctx, 表单)`；字段名以 `[]` 结尾的是数组 |

- 改完数据自己调 `ctx.render()`。
- 每次重画会换掉整页：没存的输入会丢。表单放进抽屉或弹窗，或用 `data-input` 随时存。
- 输入框有 `id` 时，重画后光标还在原处；滚动区加 `data-scroll="唯一名"` 会保留位置。

## ctx 里有什么

| 名称 | 用途 |
|---|---|
| `L(中, 英)`、`s`、`online` | 双语、显示设置、是否在线 |
| `render()`、`toast(中, 英)` | 重画、轻提示 |
| `drawer({title,body,footer,width,onClose})`、`closeDrawer()` | 右侧抽屉。内容不会随页面重画，要更新就再调一次 `drawer` |
| `confirm({title,text,ok,cancel,danger})` | 确认框，返回 `Promise<boolean>` |
| `show(title,body,footer)`、`dismiss()` | 居中弹窗 |
| `go(路由, 参数)`、`params`、`route` | 换页，如 `ctx.go('cashier-pay',{table:'A03'})` 对应 `#cashier-pay?table=A03` |
| `openTables(桌号)`、`openOrder(桌号)` | 回桌台、去点餐 |
| `data` | 共用演示数据：`tables, tableAreas, dishes, categories, orders, activeTable, selectedTable` |
| `tableState(桌)`、`billOf(桌号)` | 桌台状态、账单金额 |
| `store.get／set／remove` | 本机存储，键自动加 `pos-v4-<目录>-` |
| `entries(位置, 参数)` | 画出某位置的入口按钮 |

## 演示数据

- 桌、菜、点单用 `ctx.data`。**不要自己 import `tables.mjs`、`management.mjs`**：外壳带版本号加载，自己再加载会得到另一份数据。
- 自己的数据放目录里的 `data.mjs`，刷新后恢复；需要记住的才用 `ctx.store`。
- 金额一律用「分」。手机号等写成打码的假数据。

## 入口

`entry` 写 `{place, group?, label?, when?}`，或它们的数组。不新增常驻导航栏。

| place | 出现在 |
|---|---|
| `manage` | 系统管理左侧导航。`group` 可写 `store`、`catalog`、`system`、`account` 归入现有组；不写就归本目录的组 |
| `table-more` | 桌台页右侧详情的操作区，带 `table` 参数 |
| `order-more` | 点餐页「···」 |
| `checkout-more` | 结账弹窗的小按钮区 |
| `printer`、`messages` | 打印状态、消息弹窗的页脚 |
| `shift` | 页脚「交班」，点了直接打开该页 |

`when(参数, ctx)` 返回 false 时不显示。要的位置不在表里，找 UI 组件库会话加，不要自己改外壳。

## 组件和样式

- 组件从 `../../components/index.mjs` 取，全部变体见 [组件页](../components.html)，对照表见 [03 UI 组件清单](../../../docs/整合/03-UI组件清单.md)。
- 文字参数组件会自动转义；名字以 `Html` 结尾的和 `body`、`footer`、`lead`、`trail`、`tags`、`extra` 是现成 HTML，自己拼用户输入时先过 `esc()`。
- 缺组件时先告诉组件库会话，不要各做一套。
- 自己的 css 只写布局，类名以 `front-`、`kitchen-`、`cashier-` 开头。颜色、圆角、间距、字号只用现有变量，不写死，否则换皮肤和字号时会坏。
- 按宽度分的断点是 950 和 600；窄屏不能横向撑开。
- 状态名用 02 第三节的统一名。每页画：正常、空、读取中、读取失败、离线、没有权限（`stateView`、`skeleton`、`banner`）。

## 不要改的共用文件

`components/`、`workbenches/`、`tokens/`、`pages/registry.mjs`、`pages/host.mjs`、`pages/README.md`、`pos-ui.html`、`components.html`、`model.mjs`、`menu.mjs`、`sku.mjs`、`ui.css`，以及 `prototypes/v3`。

例外（一个文件只归一组）：A 可改 `workbenches/tables.mjs`、`workbenches/order.mjs`；B 可改 `workbenches/admin.mjs`、`components/management.mjs`、`components/sku-editor.mjs`、`components/admin.css`。C 注册动作 `cashier-checkout-open` 后，点「结账」就会打开它（带 `data-table`，用 `ctx.show` 画在结账弹窗里），不用改旧文件。跨组路由名见 02 第五节。

## 交之前

```bash
node --test 'prototypes/v4/*.test.mjs'
```

再看 1280×800、1024×768、390 宽，切英文、特大字和 Quiet 各看一遍，控制台没有报错。
