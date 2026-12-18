# Third-Party Notices

Scalpel（手术刀）的原创代码采用项目根目录 `LICENSE` 中的 MIT 协议。下列第三方组件按各自许可使用，其版权归各自作者所有。

| 组件 | 坐标 | 许可 |
|---|---|---|
| AndroidX Core KTX / Activity Compose / Compose UI / Foundation / Material3 / Material Icons Extended | `androidx.core:core-ktx`, `androidx.activity:activity-compose`, `androidx.compose.*` | Apache License 2.0 |
| AndroidX Lifecycle / Annotation / Collection / Concurrent 等传递依赖 | `androidx.lifecycle:*`, `androidx.annotation:*` 等 | Apache License 2.0 |
| Kotlin Standard Library & kotlinx.coroutines | `org.jetbrains.kotlin:*`, `org.jetbrains.kotlinx:kotlinx-coroutines-android` | Apache License 2.0 |
| libsu（root shell） | `com.github.topjohnwu.libsu:core`（JitPack） | Apache License 2.0 |
| Shizuku API / Provider | `dev.rikka.shizuku:api`, `dev.rikka.shizuku:provider` | Apache License 2.0 |

说明：

- 上述组件均为宽松型（Apache-2.0）许可，不要求衍生作品开源，也不限制本项目的许可选择；分发 APK 时请保留本声明。
- Apache License 2.0 全文：<https://www.apache.org/licenses/LICENSE-2.0>
- Shizuku 应用本体（若用户另行安装）归 RikkaApps 所有，本项目仅通过其公开 API 与该应用交互，不包含其代码。
