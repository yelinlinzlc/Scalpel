package com.scalpel.app.data

import com.scalpel.app.core.ExecResult

/** Pure parsers for the raw output of the shell scripts. */
object Parsers {

    fun splitSections(out: String): Map<String, String> {
        val map = LinkedHashMap<String, StringBuilder>()
        var cur: StringBuilder? = null
        for (line in out.lineSequence()) {
            if (line.startsWith("###")) {
                val name = line.removePrefix("###").trim()
                cur = StringBuilder()
                map[name] = cur
            } else {
                cur?.append(line)?.append('\n')
            }
        }
        return map.mapValues { it.value.toString().trim('\n') }
    }

    // ------------------------------------------------------------ Processes

    private fun parsePsMap(psText: String): Map<Int, Triple<String, Int, String>> {
        val regex = Regex("^\\s*(\\d+)\\s+(\\S+)\\s+(\\d+)\\s+(.+?)\\s*$")
        val map = HashMap<Int, Triple<String, Int, String>>()
        for (line in psText.lineSequence()) {
            val m = regex.matchEntire(line) ?: continue
            val pid = m.groupValues[1].toIntOrNull() ?: continue
            val uid = m.groupValues[3].toIntOrNull() ?: continue
            map[pid] = Triple(m.groupValues[2], uid, m.groupValues[4])
        }
        return map
    }

    fun parseProcs(out: String): List<ProcInfo> {
        val sec = splitSections(out)
        val pText = sec["P"].orEmpty()
        val psMap = parsePsMap(sec["PS"].orEmpty())
        val list = ArrayList<ProcInfo>(psMap.size.coerceAtLeast(16))
        for (line in pText.lineSequence()) {
            if (!line.startsWith("P|")) continue
            val f = line.split("|", limit = 14)
            if (f.size < 14) continue
            val pid = f[1].toIntOrNull() ?: continue
            val comm = f[13]
            val ps = psMap[pid]
            val name = ps?.third?.takeIf { it.isNotEmpty() } ?: comm
            val ppid = f[2].toIntOrNull() ?: 0
            list.add(
                ProcInfo(
                    pid = pid,
                    ppid = ppid,
                    state = f[3].firstOrNull() ?: '?',
                    threads = f[4].toIntOrNull() ?: 0,
                    nice = f[5].toIntOrNull() ?: 0,
                    startTime = f[6].toLongOrNull() ?: 0L,
                    utime = f[7].toLongOrNull() ?: 0L,
                    stime = f[8].toLongOrNull() ?: 0L,
                    rssPages = f[9].toLongOrNull() ?: 0L,
                    vsize = f[10].toLongOrNull() ?: 0L,
                    oomAdj = f[11].toIntOrNull() ?: 0,
                    selinux = f[12],
                    comm = comm,
                    uid = ps?.second ?: -1,
                    user = ps?.first ?: "?",
                    name = name,
                    isKernel = pid == 2 || ppid == 2 || ppid == 0,
                )
            )
        }
        return list
    }

    fun parseUidUsers(psText: String): Map<Int, String> {
        val regex = Regex("^\\s*(\\d+)\\s+(\\S+)\\s*$")
        val map = HashMap<Int, String>()
        for (line in psText.lineSequence()) {
            val m = regex.matchEntire(line) ?: continue
            val uid = m.groupValues[1].toIntOrNull() ?: continue
            // keep the first meaningful name; prefer non-"u0_aXXX" style names
            val user = m.groupValues[2]
            val old = map[uid]
            if (old == null || old.startsWith("u0_a") || old.startsWith("u10_a")) map[uid] = user
        }
        return map
    }

    fun parseStatLine(line: String): StatInfo? {
        val open = line.indexOf('(')
        val close = line.lastIndexOf(')')
        if (open < 0 || close < 0 || close + 2 > line.length) return null
        val rest = line.substring(close + 2).trim().split(Regex("\\s+"))
        if (rest.size < 22) return null
        return StatInfo(
            state = rest[0].firstOrNull() ?: '?',
            ppid = rest[1].toIntOrNull() ?: 0,
            utime = rest[11].toLongOrNull() ?: 0L,
            stime = rest[12].toLongOrNull() ?: 0L,
            nice = rest[16].toIntOrNull() ?: 0,
            threads = rest[17].toIntOrNull() ?: 0,
            startTime = rest[19].toLongOrNull() ?: 0L,
            vsizeBytes = rest[20].toLongOrNull() ?: 0L,
            rssPages = rest[21].toLongOrNull() ?: 0L,
        )
    }

    fun parseProcDetail(pid: Int, out: String): ProcDetail {
        val sec = splitSections(out)
        val statText = sec["STAT"].orEmpty()
        val statusText = sec["STATUS"].orEmpty()
        val valid = statText.isNotBlank() || statusText.isNotBlank()
        val stat = statText.lineSequence().mapNotNull { parseStatLine(it) }.firstOrNull()
        val status = LinkedHashMap<String, String>()
        for (line in statusText.lineSequence()) {
            val i = line.indexOf(':')
            if (i > 0) status[line.substring(0, i).trim()] = line.substring(i + 1).trim()
        }
        val smaps = LinkedHashMap<String, Long>()
        for (line in sec["SMAPS"].orEmpty().lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2) {
                val kb = parts[1].toLongOrNull() ?: continue
                smaps[parts[0].removeSuffix(":")] = kb
            }
        }
        return ProcDetail(
            pid = pid,
            stat = stat,
            status = status,
            cmdline = sec["CMDLINE"].orEmpty().trim(),
            cgroup = sec["CGROUP"].orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList(),
            smaps = smaps,
            oomAdj = sec["OOM"].orEmpty().trim().toIntOrNull(),
            ctx = sec["CTX"].orEmpty().trim(),
            environ = sec["ENVIRON"].orEmpty().lineSequence().filter { it.isNotBlank() }.take(40).toList(),
            valid = valid,
        )
    }

    fun parseThreads(out: String): List<ThreadInfo> {
        val list = ArrayList<ThreadInfo>()
        for (line in out.lineSequence()) {
            if (!line.startsWith("T|")) continue
            val f = line.split("|", limit = 7)
            if (f.size < 7) continue
            val tid = f[1].toIntOrNull() ?: continue
            list.add(
                ThreadInfo(
                    tid = tid,
                    comm = f[2],
                    state = f[3].firstOrNull() ?: '?',
                    utime = f[4].toLongOrNull() ?: 0L,
                    stime = f[5].toLongOrNull() ?: 0L,
                    nice = f[6].toIntOrNull() ?: 0,
                )
            )
        }
        return list.sortedWith(compareByDescending<ThreadInfo> { it.utime + it.stime }.thenBy { it.tid })
    }

    fun parseFds(out: String): List<FdInfo> {
        val regex = Regex("^.*?\\s(\\d+)\\s+->\\s+(.*)$")
        val list = ArrayList<FdInfo>()
        for (line in out.lineSequence()) {
            val m = regex.matchEntire(line) ?: continue
            list.add(FdInfo(m.groupValues[1], m.groupValues[2]))
        }
        return list.sortedBy { it.fd.toIntOrNull() ?: Int.MAX_VALUE }
    }

    fun parseMaps(out: String): List<MappedRegion> {
        val agg = HashMap<String, LongArray>() // sizeKb, count
        for (line in out.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"), limit = 6)
            if (parts.size < 5) continue
            val range = parts[0].split('-')
            if (range.size != 2) continue
            val start = range[0].toLongOrNull(16) ?: continue
            val end = range[1].toLongOrNull(16) ?: continue
            val sizeKb = ((end - start) / 1024).coerceAtLeast(0)
            val raw = if (parts.size >= 6) parts[5].trim() else ""
            val path = when {
                raw.isEmpty() -> "[anon]"
                raw.startsWith("[anon:") -> raw
                raw.startsWith("[anon_shmem:") -> "[anon_shmem]"
                raw.contains(" (deleted)") -> raw.removeSuffix(" (deleted)") + " (deleted)"
                else -> raw
            }
            val cur = agg[path]
            if (cur == null) agg[path] = longArrayOf(sizeKb, 1) else {
                cur[0] += sizeKb
                cur[1] += 1
            }
        }
        return agg.map { MappedRegion(it.key, it.value[0], it.value[1].toInt()) }
            .sortedByDescending { it.sizeKb }
            .take(40)
    }

    // ---------------------------------------------------------- Permissions

    fun parseRuntimePermissions(dumpsys: String): List<PermissionEntry> {
        val lines = dumpsys.lines()
        val regex = Regex("^\\s*([A-Za-z0-9_.]+):\\s*granted=(true|false)(?:,\\s*flags=\\[(.*?)\\])?.*$")
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.trim() == "runtime permissions:") {
                val indent = line.indexOf("runtime permissions:")
                val result = ArrayList<PermissionEntry>()
                var j = i + 1
                while (j < lines.size) {
                    val l = lines[j]
                    if (l.isBlank()) break
                    val lead = l.length - l.trimStart().length
                    if (lead <= indent) break
                    val m = regex.matchEntire(l)
                    if (m != null) {
                        val name = m.groupValues[1]
                        result.add(
                            PermissionEntry(
                                name = name,
                                shortName = name.substringAfterLast('.'),
                                label = PermLabels.label(name),
                                granted = m.groupValues[2] == "true",
                                flags = m.groupValues[3],
                            )
                        )
                    }
                    j++
                }
                if (result.isNotEmpty()) return result
                i = j
            } else {
                i++
            }
        }
        return emptyList()
    }

    // --------------------------------------------------------------- Device

    fun parseDevice(
        out: String,
        tracker: CpuUsageTracker,
    ): DeviceState {
        val sec = splitSections(out)
        val memMap = HashMap<String, Long>()
        for (line in sec["MEM"].orEmpty().lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2) {
                val key = parts[0].removeSuffix(":")
                val kb = parts[1].toLongOrNull() ?: continue
                memMap[key] = kb
            }
        }
        val mem = MemInfo(
            totalKb = memMap["MemTotal"] ?: 0,
            availableKb = memMap["MemAvailable"] ?: ((memMap["MemFree"] ?: 0) + (memMap["Cached"] ?: 0)),
            freeKb = memMap["MemFree"] ?: 0,
            buffersKb = memMap["Buffers"] ?: 0,
            cachedKb = (memMap["Cached"] ?: 0) + (memMap["SReclaimable"] ?: 0),
            swapTotalKb = memMap["SwapTotal"] ?: 0,
            swapFreeKb = memMap["SwapFree"] ?: 0,
            anonKb = memMap["AnonPages"] ?: 0,
            kernelKb = (memMap["KernelStack"] ?: 0) + (memMap["Slab"] ?: 0) + (memMap["PageTables"] ?: 0),
        )
        val statLines = sec["STAT"].orEmpty().lines()
        val (perCore, totalUsage) = tracker.update(statLines)

        val policies = ArrayList<CpuPolicy>()
        for (line in sec["CPUF"].orEmpty().lineSequence()) {
            if (!line.startsWith("F|")) continue
            val f = line.split("|")
            if (f.size < 9) continue
            val dir = f[1]
            val id = dir.substringAfterLast('/')
            val related = f[2].trim().split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
            val cores = if (related.isNotEmpty()) related else {
                val m = Regex("(?:policy|cpu)(\\d+)").find(id)
                listOfNotNull(m?.groupValues?.get(1)?.toIntOrNull())
            }
            policies.add(
                CpuPolicy(
                    id = id,
                    cores = cores,
                    curKhz = f[3].trim().toLongOrNull() ?: 0L,
                    minKhz = f[4].trim().toLongOrNull() ?: 0L,
                    maxKhz = f[5].trim().toLongOrNull() ?: 0L,
                    governor = f[6].trim(),
                    availGovernors = f[7].trim().split(Regex("\\s+")).filter { it.isNotEmpty() },
                    hwMaxKhz = f[8].trim().toLongOrNull() ?: 0L,
                    usage = 0,
                )
            )
        }
        val withUsage = policies.map { p ->
            val vals = p.cores.mapNotNull { perCore[it] }
            p.copy(usage = if (vals.isEmpty()) totalUsage else vals.average().toInt())
        }.sortedBy { it.cores.minOrNull() ?: 0 }

        val loads = sec["LOAD"].orEmpty().trim().split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }.take(3)
        val uptime = sec["UP"].orEmpty().trim().split(Regex("\\s+")).firstOrNull()?.toDoubleOrNull()?.toLong() ?: 0L

        // Thermal zones: OEMs expose dozens of raw sensors plus virtual / threshold channels.
        // Real temperature sensors are aggregated into a few readable groups (max per group);
        // non-temperature channels (current limits, PMIC thresholds, virtual trip points) are dropped.
        fun isNonTempZone(t: String): Boolean =
            t.contains("ibat") || t.contains("bcl") || t.startsWith("pm") || t.startsWith("vir_") ||
                t.endsWith("_tmax") || t.endsWith("_bmax") || t == "socd" || t.startsWith("sdr") ||
                t.startsWith("mmw") || t == "vbat" || t == "vbatwls" || t.contains("lvl") ||
                t.contains("current") || t.contains("ocp") || t.contains("mock") || t == "video" ||
                t == "ddr" || t.startsWith("camera")

        fun thermalGroup(type: String): String? {
            val t = type.lowercase()
            if (t.isEmpty() || isNonTempZone(t)) return null
            return when {
                t.startsWith("cpu") || t.startsWith("cpuss") || t.startsWith("cluster") -> "CPU"
                t.startsWith("gpu") -> "GPU"
                t.startsWith("mdm") || t.startsWith("modem") || t.startsWith("nrpa") ||
                    t.startsWith("ltepa") || t.startsWith("nsph") -> "基带"
                t.startsWith("wlan") || t.startsWith("wifi") -> "Wi-Fi"
                t.startsWith("chg") || t.contains("charger") || t.startsWith("usb") ||
                    t.startsWith("wireless") -> "充电"
                t == "battery" || t.startsWith("bat_") -> null // battery temperature is shown in the battery card
                t.contains("therm") || t.contains("shell") || t.contains("board") ||
                    t.contains("skin") || t.contains("back") || t == "quiet" -> "机身"
                else -> null
            }
        }

        val groupMax = LinkedHashMap<String, Float>()
        val fallback = LinkedHashMap<String, Float>()
        for (line in sec["THERM"].orEmpty().lineSequence()) {
            if (!line.startsWith("Z|")) continue
            val f = line.split("|")
            val type = f.getOrNull(1).orEmpty()
            val raw = f.getOrNull(2)?.trim()?.toFloatOrNull() ?: continue
            val c = if (raw > 1000f || raw < -1000f) raw / 1000f else raw
            if (c < -20f || c > 150f) continue
            val group = thermalGroup(type)
            if (group != null) {
                val old = groupMax[group]
                if (old == null || c > old) groupMax[group] = c
            } else if (type.isNotEmpty() && !isNonTempZone(type.lowercase()) &&
                !type.lowercase().startsWith("pm") && type.lowercase() != "battery" && !type.lowercase().startsWith("bat_")
            ) {
                // Unknown real sensor: only used when no known group exists (non-Qualcomm layouts).
                val old = fallback[type]
                if (old == null || c > old) fallback[type] = c
            }
        }
        val groupOrder = listOf("CPU", "GPU", "基带", "机身", "Wi-Fi", "充电")
        val thermal = if (groupMax.isNotEmpty()) {
            groupOrder.mapNotNull { name -> groupMax[name]?.let { ThermalZone(name, it) } }
        } else {
            fallback.entries.map { ThermalZone(it.key, it.value) }.sortedByDescending { it.tempC }.take(6)
        }

        return DeviceState(
            loaded = true,
            mem = mem,
            policies = withUsage,
            perCoreUsage = perCore,
            totalCpuUsage = totalUsage,
            loads = loads,
            uptimeSec = uptime,
            thermal = thermal,
            selinux = sec["SEL"].orEmpty().trim().ifEmpty { "-" },
            coreCount = sec["NCPU"].orEmpty().trim().toIntOrNull() ?: withUsage.sumOf { it.cores.size },
        )
    }
}

class CpuUsageTracker {
    private var last: Map<Int, LongArray> = emptyMap() // cpu -> [total, idle]

    fun update(statLines: List<String>): Pair<Map<Int, Int>, Int> {
        val now = HashMap<Int, LongArray>()
        for (line in statLines) {
            val parts = line.trim().split(Regex("\\s+"))
            val name = parts.firstOrNull() ?: continue
            if (!name.startsWith("cpu") || name.length <= 3) continue
            val idx = name.substring(3).toIntOrNull() ?: continue
            val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (nums.size < 4) continue
            val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
            val total = nums.take(8).sum()
            now[idx] = longArrayOf(total, idle)
        }
        val perCore = HashMap<Int, Int>()
        if (last.isNotEmpty()) {
            for ((idx, cur) in now) {
                val prev = last[idx] ?: continue
                val dt = cur[0] - prev[0]
                val di = cur[1] - prev[1]
                if (dt > 0) {
                    perCore[idx] = ((1f - di.toFloat() / dt) * 100f).coerceIn(0f, 100f).toInt()
                }
            }
        }
        last = now
        val total = if (perCore.isEmpty()) 0 else perCore.values.average().toInt()
        return perCore to total
    }
}

/** Chinese labels for common runtime permissions. */
object PermLabels {
    private val map = mapOf(
        "CAMERA" to "相机",
        "RECORD_AUDIO" to "录音",
        "ACCESS_FINE_LOCATION" to "精确位置",
        "ACCESS_COARSE_LOCATION" to "大致位置",
        "ACCESS_BACKGROUND_LOCATION" to "后台位置",
        "READ_CONTACTS" to "读取通讯录",
        "WRITE_CONTACTS" to "修改通讯录",
        "READ_SMS" to "读取短信",
        "SEND_SMS" to "发送短信",
        "RECEIVE_SMS" to "接收短信",
        "READ_CALL_LOG" to "读取通话记录",
        "WRITE_CALL_LOG" to "修改通话记录",
        "CALL_PHONE" to "拨打电话",
        "READ_PHONE_STATE" to "读取电话状态",
        "READ_PHONE_NUMBERS" to "读取本机号码",
        "ANSWER_PHONE_CALLS" to "接听电话",
        "READ_CALENDAR" to "读取日历",
        "WRITE_CALENDAR" to "修改日历",
        "BODY_SENSORS" to "身体传感器",
        "ACTIVITY_RECOGNITION" to "活动识别",
        "POST_NOTIFICATIONS" to "发送通知",
        "READ_EXTERNAL_STORAGE" to "读取存储",
        "WRITE_EXTERNAL_STORAGE" to "写入存储",
        "READ_MEDIA_IMAGES" to "读取图片",
        "READ_MEDIA_VIDEO" to "读取视频",
        "READ_MEDIA_AUDIO" to "读取音频",
        "READ_MEDIA_VISUAL_USER_SELECTED" to "部分照片访问",
        "BLUETOOTH_CONNECT" to "蓝牙连接",
        "BLUETOOTH_SCAN" to "蓝牙扫描",
        "BLUETOOTH_ADVERTISE" to "蓝牙广播",
        "NEARBY_WIFI_DEVICES" to "附近 Wi-Fi 设备",
        "ACCESS_LOCAL_NETWORK" to "本地网络",
        "GET_ACCOUNTS" to "读取账户",
        "ADD_VOICE_MAIL" to "语音信箱",
        "USE_SIP" to "SIP 通话",
        "PROCESS_OUTGOING_CALLS" to "处理拨出电话",
        "UWB_RANGING" to "UWB 测距",
        "READ_MEDIA_VISUAL_USER_SELECTED " to "部分照片访问",
        "ACCESS_MEDIA_LOCATION" to "照片位置信息",
    )

    fun label(full: String): String {
        val short = full.substringAfterLast('.')
        return map[short] ?: short
    }
}
