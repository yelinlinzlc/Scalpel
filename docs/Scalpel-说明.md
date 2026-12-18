# Scalpel · 手术刀 — 使用说明与验证记录

## 一、交付物

> 2026-12-18 整理：Scalpel 的全部文档已收拢到 `01_项目/Scalpel/docs/`（索引见 `docs/README.md`）；源码、APK、密钥仍分别位于 `01_项目/`、`03_安装包/`、`04_密钥/`。下表路径均相对 `娱乐/` 根目录。

| 内容 | 路径 |
|---|---|
| 正式签名 APK（12.9 MB） | `03_安装包/Scalpel-v1.0.0-release.apk` |
| 源码工程 | `01_项目/Scalpel/` |
| 签名密钥（alias `scalpel`） | `04_密钥/scalpel.jks`（口令只在本地 `01_项目/Scalpel/keystore.properties`，已 gitignore，不入库不公开） |
| 开源协议（MIT） | `01_项目/Scalpel/LICENSE` |
| 第三方许可清单 | `01_项目/Scalpel/THIRD_PARTY_NOTICES.md` |
| 使用说明（本文件） | `01_项目/Scalpel/docs/Scalpel-说明.md` |
| 路线图 / UI 契约 | `01_项目/Scalpel/docs/路线图.md`、`01_项目/Scalpel/docs/UI契约-内部.md` |
| 图标设计稿（HTML + PNG） | `01_项目/Scalpel/docs/design/icon-lab.html`、`icon-v3.png` |
| 旧版 v2 视觉稿（7 页 HTML+PNG，归档） | `01_项目/Scalpel/docs/design/mockup-v2/` |
| 真机实拍截图（19 张，已统一裁去状态栏；其中 03–06、14–17 为 v2 旧界面，19 为图标预览） | `01_项目/Scalpel/docs/screenshots/` |

- APK SHA-256：`2429F02E81716A54318D44FD9E400A251AB2814EB432A558B60FFF53B8868DCE`（2026-12-18 12:44 构建，v3 界面 + 设备数据口径修正 + 新图标）
- 图标 v3（12:44 更新）：冷白手术刀（-45°，手柄 evenOdd 镂槽）+ 单一青釉 `#5EEAD4` 刀锋描边 + 曜石径向微梯度底色；去掉旧版准星环、心电波、红点与青色圆盘。`ic_launcher_foreground/background/monochrome` 全套重绘（含 Android 13+ 主题图标剪影），应用内顶栏 `BrandMark` 改用同一路径。设计稿与预览见 `01_项目/Scalpel/docs/design/icon-lab.html`、`icon-v3.png`、`icon-512.png`；截图目录中的 `screenshots/19_图标.png` 为同一图标预览。截图说明（12:55 隐私整理）：全部真机截图裁去顶部状态栏（含时间、电量、通知与外卖进度），网络页仅保留 root 本机回环监听示例，原桌面壁纸实拍已移除。
- 设备数据口径说明（12:24 修正）：温度按「CPU / GPU / 基带 / 机身 / Wi-Fi / 充电」分组取最高值（过滤 `socd` 等虚拟阈值节点与 PMIC 电流通道，芯片结温阈值 58/75°C、机身类 42/50°C）；电池电流显示绝对值并按状态标注「充电 mA / 放电 mA」；内存卡标注「已用 = 总量 − 可用（可用含可回收缓存）」并给出可用/应用内存/缓存(可回收)/交换四项，避免误读为简单相加；SELinux 切换按钮独立一行，不再挤压数值换行。
- 界面版本说明（v3）：中性石墨黑 + 单强调色点睛；按钮归为主操作/次要/幽灵/图标/列表行动/筛选/信号键七类；全部页签改为「大标题 + 单一主视觉 + 无边框列表」；权限面板与外观套件（调色板）重做（横滑迷你预览卡、环形选中强调色）；默认关闭扫描线/环境光/网格特效，背景改为静态低重绘；预设更新为 曜石/石墨/暮蓝/琥珀/极光。
- 签名证书：`CN=Scalpel, OU=Lab, O=Scalpel`，SHA-256 `1aa116fc20f57885ad2577c82c2b04331407c90e282ae2e961636b974d21f061`
- 包名 `com.scalpel.app`，版本 `1.0.0 (1)`，minSdk 26 / targetSdk 36，**不申请 INTERNET 权限**

## 二、怎么用

1. 安装 `Scalpel-v1.0.0-release.apk`。
2. 打开后点右上角 `ROOT` 胶囊：
   - 有 KernelSU / Magisk / APatch：首次会自动弹授权，允许即可；面板里可查看 Root 方案与 SELinux 上下文，「重新检测 Root」可热刷新。
   - 只有 Shizuku：点「请求 Shizuku 授权」；若 Shizuku 未运行，可点「用 Root 一键拉起 Shizuku」（从 Shizuku APK 提取 `libshizuku.so` 以 root 启动服务端，无需电脑/无线调试）。
   - 「忽略 Root，强制使用 Shizuku」开关可强制走 Shizuku 用户服务（测试或纯 Shizuku 场景）。
3. 顶栏调色板图标打开「外观套件」：5 套预设 + 10 种强调色 + 4 种背景形态 + 5 个特效/布局开关，点击即时生效并自动保存。
4. 五个页签：进程 / 网络 / 应用 / 设备 / 终端；进程行、应用行、网络行均可点击进入详情或抽屉，操作结果以 Toast 提示，破坏性操作都有二次确认。

### 引擎能力差异

| 功能 | ROOT（libsu） | SHIZUKU（用户服务） |
|---|---|---|
| 进程/线程/FD/映射/日志、网络、应用、设备、终端 | ✅ | ✅（以 Shizuku 服务端 uid 执行；若 Shizuku 由 root 启动则也是 uid 0） |
| 冻结/恢复/强杀/终止信号、清理缓存进程、SELinux、调频、导出 APK、网络 fd→PID 归属 | ✅ | ❌ 按钮置灰并提示需要 ROOT |
| 强停应用、禁用/启用、清数据、卸载/恢复安装、权限开关、终端 | ✅ | ✅ |

## 三、真机验证记录（vivo V2520A · Android 17 / SDK 37 · KernelSU · 1080×2376）

已在真机上实际执行并通过：

- ROOT 引擎：KernelSU 授权，读取 985+ 进程 / 11,500+ 线程；进程详情（CPU%、RSS/PSS/虚拟/oom、线程 46+、FD 210、映射 40 区、logcat 着色）全部正常。
- 网络：TCP/UDP/Unix 1,674 条连接，`/proc/net` + `ls -l /proc/*/fd`（186ms）inode→PID 归属，App 图标与名称正确（QQ、抖音、信息、root 监听等）。
- 应用：603 个应用列表与运行状态；应用详情 8 项掌控；运行时权限开关实测（123云盘「发送通知」1/13→2/13→恢复 1/13，`dumpsys` 核对一致）；导出 APK 实测成功（114 MB 写入 `/sdcard/Download/Scalpel/`）。
- 设备：CPU 总占用环形仪表 + 分簇频率/占用（21% / policy0 27% / policy6 1%）；内存/Swap/电池（67% · 27.1°C · 3.91V · -563mA）/存储 321.74/457.16 GB/系统信息；**温度误读已修复**（过滤 PMIC `ibat-lvl*` 等非温度通道，现显示 cpu-0-x 43~50°C 真实温区）。
- 终端：ROOT 下 `id` / `getenforce` / `uptime` 及耗时正常；`timeout 20` 防卡死、cd 追踪、历史、快捷命令。
- 权限面板：ROOT 信息卡、Shizuku 安装/运行/授权状态、请求授权、刷新、忽略 Root 开关。
- Shizuku 引擎全流程：真机 Shizuku v13（root 模式）授权后，手写 Binder 用户服务 `com.scalpel.app:service` 绑定成功；终端 `id` → `uid=0(root)` 24ms；进程/网络/设备页在 Shizuku 引擎下全部正常。
- 一键拉起 Shizuku：杀掉 `shizuku_server` 后面板自动变为「未运行」并出现绿色按钮；点击后从 APK 提取 `libshizuku.so` 启动成功（`shizuku_server pid is ... exit with 0`），重启应用后显示「已授权 · 运行中 v13 · UID 0（root 模式）」。
- 冻结：确认框正常；`kill -STOP` 对活跃进程实测 `T (stopped)` → `kill -CONT` 恢复 `S`。注：vivo 系统会对后台应用做 cgroup 冻结，此时 SIGSTOP 处于 pending，属系统行为，不影响功能。
- 外观套件：「极简」与「夜视手术室」预设切换实测实时生效；强调色、背景形态、开关项与持久化（重装后保留）正常。
- 正式 release APK（`assembleRelease`、apksigner 校验通过）已覆盖安装到真机运行正常；未在 ROOT 模式下残留空闲 Shizuku 服务进程（懒绑定修复）。

### 危险操作实测（以 3DM游戏 `com.ws3dm.game` 为靶，用户授权）

| 操作 | 结果 | 核对方式 |
|---|---|---|
| 导出 APK（备份） | ✅ | `/sdcard/Download/Scalpel/com.ws3dm.game-3.7.1.apk`（36.2 MB） |
| 冻结（SIGSTOP） | ✅ Toast「已冻结 1 个进程（SIGSTOP）」；vivo 后台冻结使 STOP 挂起（`ShdPnd=0x40000`），按钮自动变「解冻」 | `/proc/pid/status` |
| 解冻（SIGCONT） | ✅ Toast「已解冻 1 个进程（SIGCONT）」，`ShdPnd=0`，按钮恢复「冻结」 | `/proc/pid/status` |
| 强行停止 | ✅ Toast「已强行停止 3DM游戏」，进程消失，徽章变「未运行」 | `ps` |
| 禁用 | ✅ Toast「已禁用 3DM游戏」，按钮变「启用」 | `pm list packages -d` 命中 |
| 启用 | ✅ 恢复可启动状态 | `pm list packages -d` 不再命中 |
| 清除数据 | ✅ Toast「已清除 3DM游戏 的数据（Success）」 | `/data/data` 18.5 MB → 4 KB，外置 185 KB → 4 KB |
| 卸载 | ✅ Toast「已卸载 3DM游戏」，包与 `/data/app` 目录消失 | `pm list packages`、`/data/app` |
| 用备份装回 | ✅ `pm install -r` 备份 APK 成功，版本 3.7.1（测试中清掉的数据不回） | `pm list packages` |
| 清理缓存进程 | ✅ Toast「已结束 11 个缓存进程，释放约 1.44 GB」，概览缓存归零、按钮自动置灰 | 概览卡 |
| CPU 调度器 | ✅ `walt → schedutil` Toast 成功、两簇生效；随后切回 `walt` | root 读取 `scaling_governor` |
| SELinux | ✅ `Enforcing → Permissive` Toast 成功、按钮变「恢复 Enforcing」；随后切回 `Enforcing` | root `getenforce` |

说明：卸载后详情页原本会卡在「正在读取应用信息…」，已修复为「应用已卸载或不存在 + 返回应用列表」空态；vivo 对后台应用的 cgroup 冻结会导致 SIGSTOP 挂起，已用 `frozenByUs` 记录（按 pid+startTime）保证随时可点「解冻」。

### 补充实测：系统应用「卸载(用户)」与恢复

| 对象 | 操作与结果 |
|---|---|
| 安全中心资源 `com.android.safetycenter.resources`（系统分区 APK，apex priv-app） | App 内卸载成功：确认框说明「仅对当前用户卸载，可随时恢复安装」，Toast「已从当前用户卸载…」；列表「已移除」筛选出现该应用（红标 已移除），详情页出现「恢复安装」磁贴与提示。`pm list packages` 无、`pm list packages -u` 有；用相同命令 `pm install-existing --user 0` 成功装回（在系统/APEX 分区，恢复无损）。 |
| 百度输入法定制版 `com.baidu.input_vivo`（vivo 预装，实际 APK 位于 `/system/custom/priv-app/Baidu/Baidu.apk`，但安装副本在 `/data/app`） | App 内卸载命令成功（`pm uninstall --user 0`），但此类「数据分区预装」会被 PackageManager 彻底移除：`pm list packages -u` 不再列出、`pm install-existing` 报 `NameNotFoundException`，详情页进入「应用已卸载或不存在」空态。随后用系统分区原始 APK `pm install -r -d --user 0 /system/custom/priv-app/Baidu/Baidu.apk` 成功装回，IME 服务 `com.baidu.input_vivo/.ImeVivoService` 已重新启用，默认输入法全程为搜狗未受影响（数据已被清空）。 |

据此新增的修复（10:44 版）：
1. `removedSys` 持久化记录：系统应用卸载后即使 PackageManager 不再认识它，也会留在「已移除」列表里，详情页可用缓存信息显示并提供「恢复安装」（`pm install-existing`；若系统确实不认，会如实提示失败）。
2. 卸载确认框提示：当系统应用的 APK 位于 `/data/`（数据分区预装）时，警告「卸载后可能无法通过恢复安装找回，建议先导出 APK 或改用禁用」。

未在 UI 上实测：网络详情抽屉里的「强停应用 / 强杀进程」（其底层 `am force-stop` / `kill -9` 已分别由应用详情强停、SIGSTOP/SIGCONT 用例覆盖）、应用信息跳系统设置、上述 `removedSys` 新增逻辑的端到端复测。

## 四、开发中修复的问题

1. AIDL 工具在中文路径下报编码异常 → 改为手写 Binder 协议（`IUserService.kt`）。
2. libsu 在 JitPack → 补仓库；lifecycle 2.11.1 要求 AGP 9.1 → 移除该依赖改用 `collectAsState`。
3. 网络页 fd 采集循环逐 fd fork `readlink` 超时 → 改单进程 `ls -l /proc/[0-9]*/fd | grep`，0.19s。
4. 进程详情 SELinux 上下文污染（`attr/current` 无换行）→ 补 `echo`。
5. 温度把 PMIC `ibat-lvl0/lite_tz` 当摄氏度显示 71~73°C → 过滤非温度通道。
6. 内存/电池 StatBlock 文字截断、网络行地址截断 → 调整字号/列权重/布局。
7. 用 Root 拉起 Shizuku 后同进程仍显示「未运行」（旧 binder 失效需等 Shizuku 广播）→ 轮询检测 + 明确提示 + 卡片内「刷新」按钮 + 重启后自动恢复。
8. ROOT 引擎下启动瞬间误走 Shizuku 并残留 `:service` 进程 → 用户服务懒绑定 + 启动时等待 Root 选举完成 + 拉起 Shizuku 时清理孤儿服务进程。

## 五、测试残留（都在你手机上，由你决定是否清理）

- `/sdcard/Download/Scalpel/com.mfcloudcalculate.networkdisk-3.3.6.apk`（114 MB，导出 APK 功能实测产物，可删）。
- `/data/local/tmp/` 下 `probe*.sh`、`fdtest*.sh`、`devtest.sh`、`stoptest*.sh`、`sigtest.sh`、`stopself.sh`、`stopshz.sh`、`kt.sh`、`killsvc.sh`、`psx.txt` 等测试探针脚本与截图（可删）。
- 真机上为「手术刀」授予了 Shizuku 权限（可在 Shizuku 应用内撤销）；`ignore_root` 已恢复关闭、外观已恢复默认「夜视手术室」。
- 测试期间临时启动过系统设置与 3DM游戏（已回到桌面/后台）。

## 六、后续可做（按强度排序）

1. 进程详情加「改 oom_score_adj / 杀进程组」、应用详情加 AppOps 开关。
2. 网络页增加反向域名/端口服务名标注与「仅看本机监听端口」快捷视图。
3. 外观套件增加自定义壁纸/自定义强调色取色器与字重调节。
4. 记录/回放：把一次清理或冻结操作保存为「处方」，一键复用。
