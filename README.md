<div align="center">

<img src="docs/design/icon-512.png" width="112" alt="Scalpel icon" />

# 手术刀 · Scalpel

**面向 Root / Shizuku 用户的 Android 系统透视与调校工具**

把 Android 系统剖开给你看：进程、网络、应用、设备、终端，一屏剖到底。

[![License: MIT](https://img.shields.io/badge/license-MIT-5EEAD4.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![minSdk 26](https://img.shields.io/badge/targetSdk-36-3DDC84.svg)
[![No INTERNET permission](https://img.shields.io/badge/permission-no%20INTERNET-2b2f36.svg)](#隐私与权限)

[下载最新版](../../releases/latest) · [文档索引](docs/README.md) · [更新计划](docs/路线图.md)

</div>

> 纯本地运行，**不申请 INTERNET 权限**，无账号、无广告 SDK、无遥测。不是又一个「清理大师」，而是给愿意折腾自己设备的人一把手术刀。
>
> 个人练手项目：兴趣驱动开发与维护，随缘更新，非商业产品。

| | |
|---|---|
| 应用名 / 包名 | 手术刀 / `com.scalpel.app` |
| 版本 | `1.0.0`（versionCode 1） |
| 支持系统 | Android 8.0+（minSdk 26，targetSdk 36） |
| 权限引擎 | Root（libsu）优先，Shizuku 用户服务回退；支持用 Root 一键拉起 Shizuku |
| 安装包大小 | 12.9 MB |

## 界面

<p align="center">
  <img src="docs/screenshots/01_进程.png" width="23%" alt="进程" />
  <img src="docs/screenshots/07_网络.png" width="23%" alt="网络" />
  <img src="docs/screenshots/13_外观套件.png" width="23%" alt="外观套件" />
  <img src="docs/screenshots/18_设备-温度分组.png" width="23%" alt="设备" />
</p>
<p align="center"><sub>进程 · 网络 · 外观套件 · 设备（截图已裁去状态栏；更多实拍见 <a href="docs/screenshots/">docs/screenshots</a>）</sub></p>

界面走 v3「精密仪表面板」：中性石墨黑底 + 单一青釉强调色，无花哨描边与光效；5 套预设主题、10 种强调色、3 种背景可换，全部即时生效并本地保存。

## 能做什么

| 页签 | 能力 |
|---|---|
| **进程** | 全部进程 / 内核线程实时列表：搜索，按内存、CPU、名称、PID 排序，全部 / 应用 / 系统 / 内核 / 缓存筛选；一键清理缓存进程。进程详情：CPU%、内存 / PSS / 虚拟、冻结 / 解冻（SIGSTOP / SIGCONT）、强杀、终止、停止应用、复制信息；线程 / 文件描述符 / 内存映射 / 该进程 logcat |
| **网络** | `/proc/net` TCP / UDP / Unix 连接表，按 UID + 应用图标归属；Root 下用 fd→inode 精确归属到 PID；TCP / UDP / 监听 / 已连接 / Unix 筛选；详情抽屉、复制本地/远端地址、强停应用、强杀进程 |
| **应用** | 全部应用（含已禁用 / 已移除）；详情页：强行停止、冻结 / 解冻、禁用 / 启用、清除数据、卸载 / 恢复安装、导出 APK（Root）、跳转系统应用信息；运行时权限逐项开关；实时进程与内存；系统应用「卸载(用户)」后仍保留在「已移除」并支持找回 |
| **设备** | CPU 环形总占用 + 各簇频率 / 调度器切换（Root，如 `walt` ↔ `schedutil`）；内存 / Swap；电池（电量、温度、电压、电流方向、健康）；温度按 CPU / GPU / 基带 / 机身 / Wi-Fi / 充电 分组取最高值；存储；设备与内核信息；SELinux Enforcing ↔ Permissive 切换（Root） |
| **终端** | 内置 Root / Shizuku Shell：20 秒防卡死超时、`cd` 追踪、历史记录、快捷命令、退出码 / 耗时、错误着色、清空 |
| **权限面板**（顶栏引擎胶囊） | Root 方案 / 上下文 / 重新检测；Shizuku 安装 / 运行 / 授权 / 请求授权 / 一键 Root 拉起；忽略 Root 强制走 Shizuku |
| **外观套件**（顶栏调色板） | 5 套预设（曜石 / 石墨 / 暮蓝 / 琥珀 / 极光）、10 种强调色、3 种背景形态、扫描光带 / 环境光流动 / 呼吸脉冲 / 紧凑模式 |

### 双引擎能力差异

| 能力 | Root（libsu） | Shizuku 用户服务 |
|---|---|---|
| 进程 / 线程 / FD / 映射 / 日志、网络、应用、设备、终端 | ✅ | ✅（以 Shizuku 服务端 uid 执行；Root 模式下启动的 Shizuku 也是 uid 0） |
| 冻结 / 恢复 / 强杀 / 清理缓存 / SELinux / 调频 / 导出 APK / 网络 fd→PID | ✅ | ❌ 按钮置灰并提示需要 Root |
| 强停应用、禁用 / 启用、清数据、卸载 / 恢复安装、权限开关、终端 | ✅ | ✅ |

## 安装

1. 打开 [Releases](../../releases/latest)，下载最新 `Scalpel-v1.0.0-release.apk` 安装（Android 8.0+）。
2. 准备权限引擎：Root（KernelSU / Magisk / APatch）或已安装 **Shizuku**。
3. 首次启动点顶栏 `ROOT` 胶囊：Root 用户按提示授权；纯 Shizuku 用户点「请求 Shizuku 授权」，若 Shizuku 未运行且已有 Root，可点「用 Root 一键拉起 Shizuku」。
4. 校验 SHA-256：`2429F02E81716A54318D44FD9E400A251AB2814EB432A558B60FFF53B8868DCE`（v1.0.0）。

> 系统级操作有风险：冻结、强停、禁用、清除数据、卸载、SELinux / 调度器切换都请先确认对象，并只在你自己拥有或获授权的设备上使用。详见[免责声明](#免责声明)。

## 构建

环境：JDK 17、Android SDK Platform 36 / Build-Tools 36；Gradle Wrapper 8.14、AGP 8.13.2、Kotlin 2.2.20、Compose BOM 2026.06.00。

```powershell
# Windows
.\gradlew.bat :app:assembleRelease --console=plain

# macOS / Linux
./gradlew :app:assembleRelease --console=plain
```

- 产物：`app/build/outputs/apk/release/app-release.apk`。
- **签名**：在项目根目录新建本地 `keystore.properties`（已被 `.gitignore` 忽略，**不会入库**）：

```properties
storeFile=path/to/your.jks
storePassword=your_store_password
keyAlias=your_alias
keyPassword=your_key_password
```

  未提供该文件时 release 产物不签名；debug 构建使用默认调试签名。
- 依赖源：阿里云镜像 + Google + Maven Central + JitPack（`libsu` 在 JitPack）。
- 说明：Windows 中文路径会导致 AIDL 工具报编码异常，因此 Shizuku 用户服务改为手写 Binder 协议（`IUserService.kt` / `ShizukuUserService.kt`），不依赖 AIDL。

## 架构

```
app/src/main/java/com/scalpel/app/
  App.kt / MainActivity.kt / AppViewModel.kt
  ShizukuUserService.kt / IUserService.kt        手写 Binder 用户服务
  core/      Privilege.kt  Exec.kt  Scripts.kt   权限引擎仲裁 / 执行 / 采集脚本
  data/      Models.kt  Parsers.kt  SocketParser.kt   纯函数解析层
  ui/        AppRoot.kt  ProcsScreen.kt  ProcDetailScreen.kt  NetScreen.kt
             AppsScreen.kt  AppDetailScreen.kt  SysScreen.kt  ShellScreen.kt
             PrivilegeSheet.kt  AppearanceSheet.kt  Format.kt
             theme/ Theme.kt  Effects.kt
             components/ Components.kt  Kit.kt  AppIcon.kt  ToggleRow.kt
```

- 采集走 awk 批量读 `/proc`（约 150ms / 千进程），网络 fd→inode 映射约 0.19s 一次。
- 支持 Android 13+ 主题图标（`ic_launcher_monochrome` 剪影）。
- 适配机型验证：vivo V2520A（Android 17 / SDK 37 / KernelSU），详细记录见 `docs/Scalpel-说明.md`。

## 文档

- [docs/Scalpel-说明.md](docs/Scalpel-说明.md)：交付清单、使用说明、真机验证记录、测试残留
- [docs/路线图.md](docs/路线图.md)：定位、架构、功能清单、已知边界、**v1.1+ 更新计划**（内核页 / 调频台 / zram / tcpdump / AppOps）
- [docs/UI契约-内部.md](docs/UI契约-内部.md)：v3 设计系统与页面规格
- [docs/发布指南.md](docs/发布指南.md)：发布流程与「关于 / 支持」页方案
- [docs/screenshots/](docs/screenshots/)：真机实拍 19 张
- [docs/design/](docs/design/)：图标设计稿与旧版视觉稿归档
- [docs/README.md](docs/README.md)：文档索引

## 已知边界

- Shizuku（shell uid 2000）无法强杀 / 冻结其他应用进程、写 sysfs、`setenforce` 或读取其他应用 fd，对应按钮会禁用或如实报错。
- 部分 OEM 内核禁止写 `scaling_governor` / `setenforce`，界面会显示被内核拒绝。
- 导出 APK 仅导出 base.apk，不含 split APK。
- 设备页的电池电流、CPU 占用为两次采样间的瞬时值；温度按传感器分组取最高值。
- 目前为简体中文界面。

## 隐私与权限

- **没有 `INTERNET` 权限**，应用无法联网；除 `QUERY_ALL_PACKAGES`（列出全部应用）外，只有 Shizuku API 与 AndroidX 自动合并的签名级权限。
- 不收集、不上传任何数据；所有状态保存在本机 SharedPreferences。
- Root / Shizuku 权限仅用于本机进程、网络、应用与内核接口操作。

## 致谢

- [libsu](https://github.com/topjohnwu/libsu) — topjohnwu（Root shell）
- [Shizuku](https://github.com/RikkaApps/Shizuku-API) — RikkaApps（Shizuku API / Provider）
- AndroidX / Jetpack Compose / Material 3、Kotlin、kotlinx.coroutines

第三方组件许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 免责声明

本软件会调用 Root / Shizuku 权限执行进程信号、应用禁用、卸载、清除数据、SELinux 与 CPU 调度器等系统级操作，可能造成数据丢失或系统不稳定。请仅在你自己拥有或获授权的设备上使用，并在操作前确认对象与后果。因使用本软件产生的一切直接或间接后果，作者不承担任何责任。

## 许可

原创代码与设计采用 [MIT License](LICENSE) 开源（© 2026 yelinlin）。第三方组件按其各自许可使用。
