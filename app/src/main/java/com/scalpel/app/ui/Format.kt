package com.scalpel.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatKb(kb: Long): String {
    if (kb < 0) return "-"
    if (kb < 1024) return "$kb KB"
    val mb = kb / 1024.0
    if (mb < 100) return String.format(Locale.US, "%.1f MB", mb)
    if (mb < 1024) return String.format(Locale.US, "%.0f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatBytes(bytes: Long): String = formatKb(bytes / 1024)

fun formatKbPlain(kb: Long): String {
    if (kb <= 0) return "0"
    if (kb < 1024) return "$kb KB"
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatKhz(khz: Long): String = when {
    khz <= 0 -> "-"
    khz >= 1_000_000 -> String.format(Locale.US, "%.2f GHz", khz / 1_000_000.0)
    khz >= 1000 -> String.format(Locale.US, "%.0f MHz", khz / 1000.0)
    else -> "$khz kHz"
}

/** CPU time from clock ticks (USER_HZ = 100). */
fun formatTicks(ticks: Long): String {
    val sec = ticks / 100.0
    return when {
        sec < 60 -> String.format(Locale.US, "%.1f s", sec)
        sec < 3600 -> "${(sec / 60).toInt()}m ${(sec % 60).toInt().toString().padStart(2, '0')}s"
        else -> "${(sec / 3600).toInt()}h ${((sec % 3600) / 60).toInt().toString().padStart(2, '0')}m"
    }
}

fun formatUptime(sec: Long): String {
    val d = sec / 86400
    val h = (sec % 86400) / 3600
    val m = (sec % 3600) / 60
    return if (d > 0) "${d}天 ${h}时 ${m}分" else "${h}时 ${m}分"
}

fun formatDurationMs(ms: Long): String =
    if (ms < 1000) "$ms ms" else String.format(Locale.US, "%.2f s", ms / 1000.0)

fun formatDate(ms: Long): String =
    if (ms <= 0) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

fun formatPercent(v: Float): String = String.format(Locale.US, "%.1f%%", v)

fun cpuStateName(c: Char): String = when (c) {
    'R' -> "运行"
    'S' -> "睡眠"
    'D' -> "不可中断"
    'T' -> "已冻结"
    't' -> "跟踪"
    'Z' -> "僵尸"
    'X', 'x' -> "已死"
    'I' -> "空闲"
    'K' -> "唤醒"
    'W' -> "换页"
    'P' -> "暂停"
    else -> c.toString()
}
