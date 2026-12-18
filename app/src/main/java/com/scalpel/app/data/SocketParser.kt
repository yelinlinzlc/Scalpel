package com.scalpel.app.data

/** One socket entry exactly as read from the /proc/net tables (addresses already formatted for display). */
data class RawSocket(
    val proto: Proto,
    val stateLabel: String,   // Chinese label, e.g. "已连接"
    val stateGroup: String,   // "ESTABLISHED" | "LISTEN" | "OTHER"
    val local: String,        // inet: "1.2.3.4:8080"; unix: filesystem/abstract path or "(匿名)"
    val remote: String,       // inet: "5.6.7.8:443" or "0.0.0.0:0"; unix: ""
    val localPort: Int,       // 0 for unix
    val remotePort: Int,      // 0 for unix
    val uid: Int,             // -1 for unix
    val inode: Long,
    val unixPath: String? = null,
    val txQueue: Long = 0,
    val rxQueue: Long = 0,
)

/**
 * Parser + owner resolver for the raw output of `Scripts.sockets(includeFdMap)`.
 * Pure Kotlin, no Android dependencies.
 *
 * Sections consumed: T (/proc/net/tcp), T6 (tcp6), U (udp), U6 (udp6),
 * X (/proc/net/unix) and, when requested, M (pid/fd -> inode map).
 */
object SocketParser {

    private const val ANON_UNIX = "(匿名)"
    private val WS = Regex("\\s+")

    private data class StateStyle(val label: String, val group: String)

    // 01 ESTABLISHED, 02 SYN_SENT, 03 SYN_RECV, 04 FIN_WAIT1, 05 FIN_WAIT2, 06 TIME_WAIT,
    // 07 CLOSE, 08 CLOSE_WAIT, 09 LAST_ACK, 0A LISTEN, 0B CLOSING, 0C NEW_SYN_RECV
    private val TCP_STATES: Map<String, StateStyle> = mapOf(
        "01" to StateStyle("已连接", "ESTABLISHED"),
        "02" to StateStyle("SYN_SENT", "OTHER"),
        "03" to StateStyle("SYN_RECV", "OTHER"),
        "04" to StateStyle("FIN_WAIT1", "OTHER"),
        "05" to StateStyle("FIN_WAIT2", "OTHER"),
        "06" to StateStyle("TIME_WAIT", "OTHER"),
        "07" to StateStyle("已关闭", "OTHER"),
        "08" to StateStyle("CLOSE_WAIT", "OTHER"),
        "09" to StateStyle("LAST_ACK", "OTHER"),
        "0A" to StateStyle("监听", "LISTEN"),
        "0B" to StateStyle("CLOSING", "OTHER"),
        "0C" to StateStyle("NEW_SYN_RECV", "OTHER"),
    )

    // 01 ESTABLISHED (connected), 07 CLOSE (unconnected), 0A LISTEN
    private val UDP_STATES: Map<String, StateStyle> = mapOf(
        "01" to StateStyle("已连接", "ESTABLISHED"),
        "07" to StateStyle("未连接", "OTHER"),
        "0A" to StateStyle("监听", "LISTEN"),
    )

    // 01 FREE/LISTEN, 02 CONNECTING, 03 CONNECTED, 04 DISCONNECTING
    private val UNIX_STATES: Map<String, StateStyle> = mapOf(
        "01" to StateStyle("监听", "LISTEN"),
        "02" to StateStyle("连接中", "OTHER"),
        "03" to StateStyle("已连接", "ESTABLISHED"),
        "04" to StateStyle("断开中", "OTHER"),
    )

    // ------------------------------------------------------------------ parse

    /**
     * Parse output of `Scripts.sockets()`.
     *
     * @return raw sockets from every section, and — when [includeFdMap] is true — the
     *         inode -> owning pids map built from the `###M` fd scan.
     */
    fun parse(out: String, includeFdMap: Boolean): Pair<List<RawSocket>, Map<Long, List<Int>>> {
        val sec = Parsers.splitSections(out)
        val sockets = ArrayList<RawSocket>(64)
        parseInet(sec["T"].orEmpty(), Proto.TCP, ipv6 = false, udp = false, sink = sockets)
        parseInet(sec["T6"].orEmpty(), Proto.TCP6, ipv6 = true, udp = false, sink = sockets)
        parseInet(sec["U"].orEmpty(), Proto.UDP, ipv6 = false, udp = true, sink = sockets)
        parseInet(sec["U6"].orEmpty(), Proto.UDP6, ipv6 = true, udp = true, sink = sockets)
        parseUnix(sec["X"].orEmpty(), sockets)
        val inodePids: Map<Long, List<Int>> =
            if (includeFdMap) parseFdMap(sec["M"].orEmpty()) else emptyMap()
        return sockets to inodePids
    }

    /**
     * Inet table row format (after the header):
     * `sl local rem st tx_queue:rx_queue tr:when retrnsmt uid timeout inode ...`
     * so index 1 = local, 2 = remote, 3 = state, 4 = tx:rx, 7 = uid, 9 = inode.
     */
    private fun parseInet(
        text: String,
        proto: Proto,
        ipv6: Boolean,
        udp: Boolean,
        sink: MutableList<RawSocket>,
    ) {
        val states = if (udp) UDP_STATES else TCP_STATES
        for (rawLine in text.lineSequence()) {
            val parts = rawLine.trim().split(WS)
            if (parts.size < 10) continue
            if (!parts[0].endsWith(":")) continue // header line ("sl ...") or junk
            val stRaw = parts[3]
            val style = states[normState(stRaw)] ?: StateStyle(stRaw.uppercase(), "OTHER")
            val local = parseEndpoint(parts[1], ipv6) ?: continue
            val remote = parseEndpoint(parts[2], ipv6) ?: continue
            val uid = parts[7].toIntOrNull() ?: continue
            val inode = parts[9].toLongOrNull() ?: continue
            if (inode == 0L) continue // TIME_WAIT / orphaned rows carry no inode
            val queues = parseQueues(parts[4])
            sink.add(
                RawSocket(
                    proto = proto,
                    stateLabel = style.label,
                    stateGroup = style.group,
                    local = "${local.first}:${local.second}",
                    remote = "${remote.first}:${remote.second}",
                    localPort = local.second,
                    remotePort = remote.second,
                    uid = uid,
                    inode = inode,
                    txQueue = queues.first,
                    rxQueue = queues.second,
                )
            )
        }
    }

    /** UNIX table row format: `Num RefCount Protocol Flags Type St Inode Path` (path may be empty). */
    private fun parseUnix(text: String, sink: MutableList<RawSocket>) {
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val f = line.split(WS, limit = 8)
            if (f.size < 7) continue
            val inode = f[6].toLongOrNull() ?: continue // also skips the header row
            val stRaw = f[5]
            val style = UNIX_STATES[normState(stRaw)] ?: StateStyle(stRaw.uppercase(), "OTHER")
            val path = f.getOrNull(7)?.trim().orEmpty()
            sink.add(
                RawSocket(
                    proto = Proto.UNIX,
                    stateLabel = style.label,
                    stateGroup = style.group,
                    local = path.ifEmpty { ANON_UNIX },
                    remote = "",
                    localPort = 0,
                    remotePort = 0,
                    uid = -1,
                    inode = inode,
                    unixPath = path.ifEmpty { null },
                )
            )
        }
    }

    // `###M` is the filtered output of `ls -l /proc/<pid>/fd` over every process:
    // "/proc/<pid>/fd:" header lines followed by "... 45 -> socket:[15139]" lines.
    private val fdHeaderRegex = Regex("^/proc/(\\d+)/fd:$")
    private val fdSocketRegex = Regex("->\\s*socket:\\[(\\d+)]")

    private fun parseFdMap(text: String): Map<Long, List<Int>> {
        val map = HashMap<Long, MutableList<Int>>()
        var curPid = -1
        for (rawLine in text.lineSequence()) {
            val s = rawLine.trim()
            if (s.isEmpty()) continue
            val header = fdHeaderRegex.matchEntire(s)
            if (header != null) {
                curPid = header.groupValues[1].toIntOrNull() ?: -1
                continue
            }
            if (curPid < 0) continue
            val m = fdSocketRegex.find(s) ?: continue
            val inode = m.groupValues[1].toLongOrNull() ?: continue
            val list = map.getOrPut(inode) { ArrayList(2) }
            if (!list.contains(curPid)) list.add(curPid)
        }
        return map
    }

    private fun normState(raw: String): String {
        val u = raw.trim().uppercase()
        return if (u.length == 1) "0$u" else u
    }

    /** Parse `HEXADDR:HEXPORT` into (formatted ip, port). */
    private fun parseEndpoint(token: String, ipv6: Boolean): Pair<String, Int>? {
        val colon = token.lastIndexOf(':')
        if (colon <= 0) return null
        val port = token.substring(colon + 1).toIntOrNull(16) ?: return null
        val hex = token.substring(0, colon)
        val ip = (if (ipv6) decodeIpv6(hex) else decodeIpv4(hex)) ?: return null
        return ip to port
    }

    /** `tx_queue:rx_queue`, both hex. */
    private fun parseQueues(token: String): Pair<Long, Long> {
        val i = token.indexOf(':')
        if (i < 0) return 0L to 0L
        val tx = token.substring(0, i).toLongOrNull(16) ?: 0L
        val rx = token.substring(i + 1).toLongOrNull(16) ?: 0L
        return tx to rx
    }

    // -------------------------------------------------------- address decoding

    /** 8 hex chars, little-endian bytes: `0100007F` -> `127.0.0.1`. */
    private fun decodeIpv4(hex: String): String? {
        if (hex.length != 8) return null
        val b = IntArray(4)
        for (i in 0 until 4) {
            val p = (3 - i) * 2
            b[i] = hex.substring(p, p + 2).toIntOrNull(16) ?: return null
        }
        return "${b[0]}.${b[1]}.${b[2]}.${b[3]}"
    }

    /** 32 hex chars = four little-endian 32-bit words -> 16 network-order bytes -> text form. */
    private fun decodeIpv6(hex: String): String? {
        if (hex.length != 32) return null
        val bytes = IntArray(16)
        for (i in 0 until 16) {
            // byte i lives in word (i / 4); within a word the bytes are stored reversed
            val pair = (i / 4) * 8 + (3 - (i % 4)) * 2
            bytes[i] = hex.substring(pair, pair + 2).toIntOrNull(16) ?: return null
        }
        if (bytes.all { it == 0 }) return "::"
        // IPv4-mapped ::ffff:a.b.c.d -> plain dotted quad
        var mapped = true
        for (i in 0 until 10) {
            if (bytes[i] != 0) {
                mapped = false
                break
            }
        }
        if (mapped && bytes[10] == 0xFF && bytes[11] == 0xFF) {
            return "${bytes[12]}.${bytes[13]}.${bytes[14]}.${bytes[15]}"
        }
        val groups = IntArray(8) { (bytes[it * 2] shl 8) or bytes[it * 2 + 1] }
        // compress the longest run of zero groups (length >= 2); first run wins a tie
        var bestStart = -1
        var bestLen = 0
        var i = 0
        while (i < 8) {
            if (groups[i] == 0) {
                var j = i
                while (j < 8 && groups[j] == 0) j++
                val len = j - i
                if (len >= 2 && len > bestLen) {
                    bestStart = i
                    bestLen = len
                }
                i = j
            } else {
                i++
            }
        }
        val sb = StringBuilder()
        i = 0
        while (i < 8) {
            if (i == bestStart) {
                sb.append("::")
                i += bestLen
                continue
            }
            if (sb.isNotEmpty() && !sb.endsWith(":")) sb.append(':')
            sb.append(groups[i].toString(16))
            i++
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- resolve

    /**
     * Turn raw sockets into display [SocketInfo] rows: attach owning pids, owner label,
     * optional package and a unique list key, then sort by protocol / state / owner / port.
     */
    fun resolve(
        raw: List<RawSocket>,
        inodePids: Map<Long, List<Int>>,
        uidUser: Map<Int, String>,
        index: AppIndex?,
        procs: List<ProcInfo>,
    ): List<SocketInfo> {
        val procsByPid = procs.associateBy { it.pid }
        val usedKeys = HashMap<String, Int>()
        val result = ArrayList<SocketInfo>(raw.size)

        for (r in raw) {
            val pids = inodePids[r.inode].orEmpty().distinct().sorted()
            if (r.proto == Proto.UNIX) {
                // Drop unnamed anonymous kernel sockets (no path, no owning process).
                if (r.unixPath == null && pids.isEmpty()) continue
                val owner = if (pids.isNotEmpty()) {
                    unixOwner(procsByPid[pids.first()], pids.first())
                } else {
                    Triple("内核 / 系统", null, "")
                }
                val key = uniqueKey(usedKeys, "unix:${r.inode}:${r.unixPath.orEmpty()}")
                result.add(
                    SocketInfo(
                        key = key,
                        proto = r.proto,
                        stateLabel = r.stateLabel,
                        stateGroup = r.stateGroup,
                        local = r.local,
                        remote = r.remote,
                        localPort = r.localPort,
                        remotePort = r.remotePort,
                        uid = r.uid,
                        inode = r.inode,
                        unixPath = r.unixPath,
                        pids = pids,
                        ownerLabel = owner.first,
                        ownerPkg = owner.second,
                        ownerUser = owner.third,
                        txQueue = r.txQueue,
                        rxQueue = r.rxQueue,
                    )
                )
            } else {
                val owner = inetOwner(r.uid, uidUser, index)
                val key = uniqueKey(
                    usedKeys,
                    "${r.proto.name}:${r.local}:${r.remote}:${r.inode}:${r.uid}",
                )
                result.add(
                    SocketInfo(
                        key = key,
                        proto = r.proto,
                        stateLabel = r.stateLabel,
                        stateGroup = r.stateGroup,
                        local = r.local,
                        remote = r.remote,
                        localPort = r.localPort,
                        remotePort = r.remotePort,
                        uid = r.uid,
                        inode = r.inode,
                        unixPath = r.unixPath,
                        pids = pids,
                        ownerLabel = owner.first,
                        ownerPkg = owner.second,
                        ownerUser = owner.third,
                        txQueue = r.txQueue,
                        rxQueue = r.rxQueue,
                    )
                )
            }
        }

        return result.sortedWith(
            compareBy<SocketInfo> { protoRank(it.proto) }
                .thenBy { stateRank(it.stateGroup) }
                .thenBy { it.ownerLabel.lowercase() }
                .thenBy { it.localPort }
        )
    }

    /** Owner triple: (label, package, user) for a UNIX socket with an owning pid. */
    private fun unixOwner(proc: ProcInfo?, pid: Int): Triple<String, String?, String> {
        if (proc == null) return Triple("PID $pid", null, "PID $pid")
        val label = proc.appLabel?.takeIf { it.isNotBlank() }
            ?: proc.name.takeIf { it.isNotBlank() }
            ?: proc.pkg?.takeIf { it.isNotBlank() }
            ?: proc.comm.takeIf { it.isNotBlank() }
            ?: "PID $pid"
        return Triple(label, proc.pkg, proc.user)
    }

    /** Owner triple: (label, package, user) for an inet socket, keyed by uid. */
    private fun inetOwner(
        uid: Int,
        uidUser: Map<Int, String>,
        index: AppIndex?,
    ): Triple<String, String?, String> {
        if (uid >= 10000) {
            val app = index?.byUid?.get(uid)?.firstOrNull()
            if (app != null) {
                val label = app.label.ifBlank { app.pkg }
                return Triple(label, app.pkg, label)
            }
            val user = uidUser[uid] ?: "u$uid"
            return Triple(user, null, user)
        }
        val user = uidUser[uid] ?: when (uid) {
            0 -> "root"
            1000 -> "system"
            else -> "uid $uid"
        }
        val label = when {
            uid == 0 -> "root"
            user.startsWith("u0_a") || user.startsWith("u10_a") -> "UID $uid"
            else -> user
        }
        return Triple(label, null, user)
    }

    /** First occurrence keeps [base]; duplicates get a numeric suffix so list keys stay unique. */
    private fun uniqueKey(seen: MutableMap<String, Int>, base: String): String {
        val n = seen.getOrDefault(base, 0)
        seen[base] = n + 1
        return if (n == 0) base else "$base:$n"
    }

    private fun protoRank(proto: Proto): Int = when (proto) {
        Proto.TCP -> 0
        Proto.TCP6 -> 1
        Proto.UDP -> 2
        Proto.UDP6 -> 3
        Proto.UNIX -> 4
    }

    private fun stateRank(group: String): Int = when (group) {
        "LISTEN" -> 0
        "ESTABLISHED" -> 1
        else -> 2
    }
}
