# 餐饮 POS v4 原型

整体布局和可定制项与 [v3](../v3/README.md) 相同，界面换成 NearShop Pocket 风格，并按 [02 业务组件清单](../../docs/整合/02-业务组件清单.md) 补齐了 55 页。启动方式同 v3，入口：[桌台](http://127.0.0.1:8765/v4/pos-ui.html#tables)、[点餐](http://127.0.0.1:8765/v4/pos-ui.html#order)、[组件](http://127.0.0.1:8765/v4/components.html)。

- Pocket 样式在 `tokens/pocket.css`，只在「组件风格 = Pocket」时生效；换回 Quiet 等风格时用 v3 的基础样式。
- NearGo 样式在 `tokens/neargo.css`，是可选风格，以 Pocket 样式为底座，只写不同的部分：深色顶栏和动作区、金色只标当前页、数量和下一步。字号七档、字重两档，见[03 第十节](../../docs/整合/03-UI组件清单.md)。
- 默认值：组件风格 Pocket、皮肤墨黑、字体 GlobalOne UI（Pocket 自带字体，文件在 `tokens/fonts/`，比 Pocket 仓库的少一张竖排表，否则浏览器拒收；缺字用 Noto Sans SC 补）；其余默认与 v3 相同（L1、紧凑、标准字号等）。
- 显示偏好和桌台坐标存在 `pos-v4-*`，与 v3 分开。
- 补上了 v3 引用但没有定义的桌台状态色、字号等令牌，并修正桌台卡片文字重叠。
- 无图菜品在 Pocket 风格下显示首字色块。

## 组件库与新页面

- 新组件在 `components/`：`base.mjs`（基础）、`business.mjs`（业务）、`overlays.mjs`（抽屉、确认框），统一从 `index.mjs` 取；样式在 `lib.css`。全部变体见[组件页](http://127.0.0.1:8765/v4/components.html)，对照表见 [03 UI 组件清单](../../docs/整合/03-UI组件清单.md)。
- 新页面放 `pages/front`、`pages/kitchen`、`pages/cashier`，由外壳自动加载，约定见 [pages/README.md](pages/README.md)。前台 18 页、厨房与设定 19 页、收银与运营 18 页，入口在系统管理左侧导航和各页的「更多」；[前台画面总览](http://127.0.0.1:8765/v4/pos-ui.html#front-index) 可直接打开前台每个状态。
- 桌台页和点餐页已换用新组件。桌台为七态，原「已结账」并进待清台并加「已付清」标记，清台一步完成；橙色留给待结账和结账中，待清台为灰色。
- 状态名照 [02 业务组件清单](../../docs/整合/02-业务组件清单.md) 第三节。演示数据七种状态的桌都有。
- 管理页的改动会带到点餐：服务费率、必选口味、加料、沽清。点餐页的预计应收和结账弹窗用同一套数，含整单折扣和其他优惠券。
- 还没接上：供应菜单的时段和渠道、后台套餐设定、茶位费／打包费／最低消费，都不影响点餐页。

验证：`node --test 'prototypes/v4/*.test.mjs'`。

未包含：Android 端的「分散 / 混合」操作模式和拖动编辑布局（见 [方案](../../docs/android/收银页操作布局与拖动方案-2026-11-12.md)），v3 网页原型本来也没有。
