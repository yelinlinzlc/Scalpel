# Scalpel UI 设计系统 v3（现行）

包名 `com.scalpel.app`，Kotlin + Jetpack Compose (Material3 1.4.0，material-icons-extended 1.7.8)。
本文件描述 v3「精密仪表面板」设计系统；旧 v2 契约（英文 eyebrow、发光主视觉、彩色描边等）已废弃。

## 0. 设计原则

- 中性石墨黑底 + **单一强调色点睛**（只给选中 LED、主按钮、数据条、实时点）；选中态用白/浅灰而不是彩色。
- 深度靠明度分层与发丝线（白 7%）；无彩色描边、无彩色图标底块、无网格/CRT/扫描线/发光主视觉（扫描光带与环境光流动仅作可选开关，默认关闭）。
- 中文大标题 + 强排版层级；不出现英文大写小标（`SectionHeader.eyebrow` 参数仅为源码兼容保留，不再渲染）。
- 每屏一个主视觉（`GlassCard(highlighted = true)`）；数字用等宽字体，正文用系统 sans；不画无意义占位符「—」，避免多字段拼接导致的「…」截断。
- 信息只出现一次：不在徽章/统计/标题里重复同一数据。
- 品牌标：冷白手术刀（手柄右上、刀尖左下，-45°），仅刀锋一条青釉 `#5EEAD4` 描边；启动图标 = 曜石径向微梯度底（`#16191F → #0A0B0F → #07080B`）+ 同一刀身（手柄 evenOdd 镂槽），另有 Android 13+ 单色主题图标剪影；应用顶栏 `BrandMark` 与图标同几何。旧准星环 + 心电波标志已废弃。

## 1. Token（`ui/theme/Theme.kt`）

- 颜色（`LocalPalette.current`）：`bgTop/bgBottom` 页面渐变（根节点绘制，屏幕透明）；`surface / surfaceHi / surfaceTop` 三级明度；`border`（白 7% 发丝线）/ `borderHi`（白 16%，高亮卡片）；`accent / onAccent / accentSoft`；语义色 `lime / amber / red / blue / violet`（仅状态点、Badge、危险/警告操作）；`text / text2 / text3`。
- 尺寸 `Dim`：`page=16dp` `section=18dp` `gap=12dp` `card=16dp` `radiusL=20dp` `radiusM=14dp` `radiusS=10dp` `row=60dp` `touch=44dp`。
- 字号：28sp 页签大标题；30–38sp hero 数字；20sp 面板标题；15–16sp 区块标题；14–14.5sp 行标题；12.5–13.5sp 次要；10.5–11.5sp 说明。
- 预设（`Themes.presets`）：`obsidian 曜石`（默认，石墨黑+青釉）/ `graphite 石墨`（纯黑白）/ `dusk 暮蓝` / `amber 琥珀` / `aurora 极光`（仅它默认开环境光流动）。强调色 10 个低饱和色（青釉/月白/雾蓝/紫藤/绯樱/琥珀/松绿/柠黄/朱砂/银灰）；背景 微光/极光/纯黑；效果开关 扫描光带/环境光流动/呼吸脉冲/紧凑模式。

## 2. 组件库（`ui/components/Kit.kt`，现行；`Components.kt` 仅保留 ConfirmDialog / MonoBlock / SheetContainer 等旧件）

- 容器：`GlassCard(modifier, padding, tone, highlighted, onClick, content)`、`SectionHeader(title, modifier, eyebrow=忽略, action)`、`RowDivider`、`TabHeader(title, modifier, subtitle, actions)`、`TopBarDetail(title, onBack, modifier, subtitle, actions)`。
- 数据：`BigNumber(value, modifier, unit, label, color, size)`、`MiniStat(value, label, modifier, color)`、`InfoLine(label, value, modifier, valueColor, mono)`、`MeterBar(fraction, tone, modifier, height)`、`SparkBars(values, modifier, tone, height)`、`StatusDot(color, modifier, size, pulse)`、`Badge(text, tone, modifier)`、`EmptyState(...)`。
- 控件：`SegmentedControl`（中性滑块，白字选中）、`FilterPill`（中性；tone 参数忽略）、`SearchField`、`PrimaryButton`（强调色实底，每屏 ≤1）、`SecondaryButton`（中性底+发丝线；accent 语气=黑白，amber/red 等语义语气仅染色图标与文字）、`GhostButton`、`IconAction`（默认裸图标，仅 `filled=true` 为主色实底）、`ActionRow`（裸线性图标+标题+命令副标题+箭头）、`SwitchRow`。
- 图标：统一 `Icons.Outlined.*`；回退头像 `AppIcon` 为中性单字块（不再使用彩色渐变）。

## 3. 按钮归类

| 类别 | 组件 | 用法 |
|---|---|---|
| 主操作 | `PrimaryButton` | 每屏/每抽屉最多一个（请求授权、一键拉起 Shizuku、空态返回） |
| 次要/危险 | `SecondaryButton(tone=red/amber/...)` | 中性底，仅图标+文字染色；破坏性确认仍走 `ConfirmDialog` |
| 幽灵 | `GhostButton` | 刷新、查看全部、清空、恢复默认 |
| 图标 | `IconAction` | 页眉/行内紧凑动作（默认无底色） |
| 列表行动 | `ActionRow` | 应用详情/进程详情成组操作，`subtitle` 写将执行的命令；同名功能不重复出现 |
| 信号键 | `SignalKey`（ProcDetail 私有） | 进程详情 4 个信号操作：图标在上、二字标签在下，62dp 高 |
| 筛选 | `SegmentedControl` / `FilterPill` | 互斥主维度用分段（标签不带数量），附加维度用胶囊 |

## 4. 页面结构

- 页签页：`AppHeader`（全局：小 logo + 单引擎胶囊 + 裸调色板图标）→ `TabHeader`（大标题 + 副标题 + 右侧图标）→ 固定筛选区（`SearchField` / `SegmentedControl` / `FilterPill`）→ `LazyColumn`（左右 16dp，底 28dp）。
- 每屏一个 hero：`GlassCard(highlighted = true)`（`ScanlineBeam` 叠加但默认被预设关闭）。
- 列表无卡片无描边，行间 `RowDivider`；行高 56–64dp。
- 全屏详情：`TopBarDetail`（自带 statusBarsPadding）+ `BackHandler` + LazyColumn。
- 底部导航：无指示条/无底色块；选中 = 白字白图标 + 3dp 强调色 LED 点。
- 设备数据口径：温度按 CPU/GPU/基带/机身/Wi-Fi/充电 分组取最高值（芯片结温阈值 58/75°C，机身类 42/50°C）；电池电流 = 绝对值 + 充电/放电标注；内存「已用 = 总量 − 可用（可用含可回收缓存，各项不作简单相加）」。

## 5. 屏幕清单

`AppsScreen / AppDetailScreen / ProcsScreen / ProcDetailScreen / NetScreen / SysScreen / ShellScreen` + `PrivilegeSheet`（权限引擎）+ `AppearanceSheet`（调色板：横滑迷你预览卡、环选强调色、背景与效果开关）+ `AppRoot`。

VM 与数据层接口未变，详见 `AppViewModel.kt`、`core/Privilege.kt`、`core/Scripts.kt`、`data/Parsers.kt`、`data/SocketParser.kt`。
