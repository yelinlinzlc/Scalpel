package com.scalpel.app.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.GhostButton
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.InfoLine
import com.scalpel.app.ui.components.MonoBlock
import com.scalpel.app.ui.components.PrimaryButton
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SheetContainer
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.components.SwitchRow
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/**
 * Privilege sheet v3: quiet graphite cards with a bare line icon per provider, status badge in the
 * header, ghost action on the right, info rows beneath a divider, and one primary action when an
 * authorization / start step is actually needed.
 */
@Composable
fun PrivilegeSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val root by vm.root.collectAsState()
    val shizuku by vm.shizuku.collectAsState()
    val engine by vm.engine.collectAsState()
    val ignoreRoot by vm.ignoreRoot.collectAsState()
    val checkingRoot by vm.checkingRoot.collectAsState()
    var starting by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf<String?>(null) }
    val toast: (String) -> Unit = { msg -> Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }

    SheetContainer(onDismiss = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("权限引擎", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "优先使用 ROOT；不可用时回退到 SHIZUKU 用户服务（shell 身份）。修改即时生效。",
                color = pal.text2,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(Dim.section))

            // ------------------------------------------------------------ ROOT
            GlassCard(padding = 0.dp, highlighted = root.available) {
                Column(Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (root.available) pal.text else pal.text3,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "ROOT",
                            color = pal.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        when {
                            root.available -> Badge("已获取", pal.lime)
                            checkingRoot || !root.checked -> Badge("检测中", pal.amber)
                            else -> Badge("未授权", pal.text3)
                        }
                        Spacer(Modifier.weight(1f))
                        GhostButton(
                            text = if (checkingRoot) "检测中" else "重新检测",
                            icon = Icons.Outlined.Refresh,
                            enabled = !checkingRoot,
                            onClick = {
                                scope.launch {
                                    val r = vm.recheckRoot()
                                    toast(if (r.available) "Root 可用：${r.manager}" else "未获取 Root")
                                }
                            },
                        )
                    }
                    Text(
                        text = if (root.available) "${root.manager} ${root.managerVersion}".trim() else "未检测到可用的 root shell",
                        color = pal.text2,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 32.dp, end = 10.dp, top = 1.dp),
                    )
                }
                if (root.available) {
                    RowDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        InfoLine("UID", "0 (root)")
                        InfoLine("SELinux 上下文", root.context)
                        InfoLine(
                            "SELinux 状态",
                            root.selinux,
                            valueColor = when (root.selinux) {
                                "Enforcing" -> pal.lime
                                "Permissive" -> pal.amber
                                else -> pal.text
                            },
                        )
                    }
                } else if (root.checked && !checkingRoot) {
                    RowDivider(Modifier.padding(horizontal = 16.dp))
                    Text(
                        "未获取 Root：请确认已安装 KernelSU / Magisk / APatch，并在授权弹窗中允许本应用。授权后点「重新检测」，或重启应用。",
                        color = pal.text2,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            Spacer(Modifier.height(Dim.gap))

            // --------------------------------------------------------- SHIZUKU
            GlassCard(padding = 0.dp, highlighted = shizuku.running && shizuku.authorized) {
                Column(Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = if (shizuku.running) pal.text else pal.text3,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "SHIZUKU",
                            color = pal.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        when {
                            shizuku.running && shizuku.authorized -> Badge("已授权", pal.accent)
                            shizuku.running -> Badge("等待授权", pal.amber)
                            shizuku.installed -> Badge("未运行", pal.text3)
                            else -> Badge("未安装", pal.red)
                        }
                        Spacer(Modifier.weight(1f))
                        GhostButton(
                            text = "刷新",
                            icon = Icons.Outlined.Refresh,
                            onClick = {
                                vm.refreshShizukuState()
                                toast(if (vm.shizuku.value.running) "Shizuku 服务运行中" else "未检测到 Shizuku 服务")
                            },
                        )
                    }
                    Text(
                        text = when {
                            shizuku.running && shizuku.authorized && shizuku.uid == 0 -> "服务运行中 · root 模式（可执行全部操作）"
                            shizuku.running && shizuku.authorized -> "服务运行中 · shell 模式（uid 2000）"
                            shizuku.running -> "Shizuku 服务正在运行，需要授权本应用"
                            shizuku.installed -> "Shizuku 已安装，但服务未启动"
                            else -> "未安装 Shizuku 应用"
                        },
                        color = pal.text2,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(start = 32.dp, end = 10.dp, top = 1.dp),
                    )
                }
                RowDivider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    InfoLine("安装", if (shizuku.installed) "已安装" else "未安装", valueColor = if (shizuku.installed) pal.text else pal.red)
                    InfoLine("服务", if (shizuku.running) "运行中 · v${shizuku.version}" else "未运行")
                    if (shizuku.authorized) {
                        InfoLine("守护进程 UID", "${shizuku.uid}（${if (shizuku.uid == 0) "root 模式" else "adb / shell 模式"}）")
                        if (shizuku.selinux.isNotBlank()) InfoLine("SELinux 上下文", shizuku.selinux)
                    }
                }
                if (shizuku.binding) {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(pal.accent, size = 5.dp, pulse = true)
                        Spacer(Modifier.width(7.dp))
                        Text("正在连接用户服务…", color = pal.text2, fontSize = 12.sp)
                    }
                }
                if (shizuku.denied && shizuku.running && !shizuku.authorized) {
                    Text(
                        "上次授权被拒绝，请再次点击请求并在 Shizuku 弹窗中选择「允许」。",
                        color = pal.amber,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (shizuku.running && !shizuku.authorized) {
                    PrimaryButton(
                        text = "请求 Shizuku 授权",
                        onClick = { vm.requestShizukuPermission() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (shizuku.installed && !shizuku.running && root.available) {
                    PrimaryButton(
                        text = if (starting) "正在拉起 Shizuku…" else "用 Root 一键拉起 Shizuku",
                        icon = Icons.Outlined.Bolt,
                        enabled = !starting,
                        onClick = {
                            scope.launch {
                                starting = true
                                logText = vm.startShizukuViaRoot()
                                starting = false
                                toast(if (vm.shizuku.value.running) "Shizuku 已启动" else "启动完成，结果见下方输出")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (!shizuku.installed) {
                    PrimaryButton(
                        text = "前往下载 Shizuku",
                        icon = Icons.Outlined.OpenInNew,
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku/releases/latest"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                ctx.startActivity(intent)
                            } catch (_: Throwable) {
                                toast("无法打开浏览器")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (logText != null) {
                    MonoBlock(
                        logText.orEmpty().takeLast(500),
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                    )
                }
            }

            Spacer(Modifier.height(Dim.section))

            // -------------------------------------------------- Engine & options
            SectionHeader("当前引擎")
            Spacer(Modifier.height(8.dp))
            GlassCard(padding = 0.dp) {
                val (label, color, desc) = when (engine) {
                    Engine.ROOT -> Triple("ROOT", pal.lime, "全部功能可用：进程冻结/信号、清理缓存、SELinux、调度器、导出 APK、网络进程归属。")
                    Engine.SHIZUKU -> Triple("SHIZUKU", pal.accent, "以 ${if (shizuku.uid == 0) "root" else "shell(2000)"} 身份执行：应用管理、权限开关、强行停止、网络列表、终端可用；冻结/信号/SELinux/调频/导出 APK 仍需要 ROOT。")
                    Engine.NONE -> Triple("无可用引擎", pal.red, "请先完成 ROOT 或 SHIZUKU 授权，否则所有系统操作不可用。")
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(color, size = 7.dp, pulse = engine != Engine.NONE)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            color = pal.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.5.sp,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(desc, color = pal.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
                }
                SwitchRow(
                    title = "忽略 Root，强制使用 Shizuku",
                    subtitle = "用于测试或只想走 Shizuku 的场景；开启后不会再调用 root shell。",
                    checked = ignoreRoot,
                    onChange = { vm.setIgnoreRoot(it) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
