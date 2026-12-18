package com.scalpel.app.core

/** All shell scripts executed through the privilege engine. Keep them POSIX + toybox friendly. */
object Scripts {

    /** Full process harvest: awk over /proc/<pid>/stat + ps for names / uids. */
    val procs: String = """
        echo "###P"
        awk '
        {
          line=${'$'}0
          p=FILENAME; sub(/^\/proc\//,"",p); sub(/\/stat${'$'}/,"",p)
          comm=line; sub(/^[^(]*\(/,"",comm); sub(/\).*${'$'}/,"",comm)
          rest=line; sub(/^.*\) /,"",rest)
          split(rest,a," ")
          ctx=""; f="/proc/" p "/attr/current"; getline ctx < f; close(f)
          oa=""; f="/proc/" p "/oom_score_adj"; getline oa < f; close(f)
          printf "P|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s\n", p, a[2], a[1], a[18], a[17], a[20], a[12], a[13], a[22], a[21], oa, ctx, comm
        }' /proc/[0-9]*/stat 2>/dev/null
        echo "###PS"
        ps -A -o PID,USER,UID,NAME 2>/dev/null
    """.trimIndent()

    fun procDetail(pid: Int): String = """
        echo "###STAT"; cat /proc/$pid/stat 2>/dev/null
        echo "###STATUS"; cat /proc/$pid/status 2>/dev/null
        echo "###CMDLINE"; tr '\0' ' ' < /proc/$pid/cmdline 2>/dev/null; echo
        echo "###CGROUP"; cat /proc/$pid/cgroup 2>/dev/null
        echo "###SMAPS"; grep -E "^(Rss|Pss|Shared_Clean|Shared_Dirty|Private_Clean|Private_Dirty|Swap|SwapPss|Anonymous|Locked):" /proc/$pid/smaps_rollup 2>/dev/null
        echo "###OOM"; cat /proc/$pid/oom_score_adj 2>/dev/null
        echo "###CTX"; cat /proc/$pid/attr/current 2>/dev/null; echo
        echo "###ENVIRON"; tr '\0' '\n' < /proc/$pid/environ 2>/dev/null | head -n 40
    """.trimIndent()

    fun procThreads(pid: Int): String = """
        awk '
        {
          line=${'$'}0
          p=FILENAME; sub(/^\/proc\/[0-9]+\/task\//,"",p); sub(/\/stat${'$'}/,"",p)
          comm=line; sub(/^[^(]*\(/,"",comm); sub(/\).*${'$'}/,"",comm)
          rest=line; sub(/^.*\) /,"",rest)
          split(rest,a," ")
          printf "T|%s|%s|%s|%s|%s|%s\n", p, comm, a[1], a[12], a[13], a[17]
        }' /proc/$pid/task/*/stat 2>/dev/null
    """.trimIndent()

    fun procFds(pid: Int): String = "ls -l /proc/$pid/fd 2>/dev/null"

    fun procMaps(pid: Int): String = "cat /proc/$pid/maps 2>/dev/null"

    fun procLog(pid: Int): String = "logcat -d -t 240 --pid=$pid 2>/dev/null | tail -n 160"

    fun sockets(includeFdMap: Boolean): String {
        val sb = StringBuilder()
        sb.append("echo \"###T\"; cat /proc/net/tcp 2>/dev/null\n")
        sb.append("echo \"###T6\"; cat /proc/net/tcp6 2>/dev/null\n")
        sb.append("echo \"###U\"; cat /proc/net/udp 2>/dev/null\n")
        sb.append("echo \"###U6\"; cat /proc/net/udp6 2>/dev/null\n")
        sb.append("echo \"###X\"; cat /proc/net/unix 2>/dev/null\n")
        sb.append("echo \"###USERS\"; ps -A -o UID,USER 2>/dev/null | sort -u\n")
        if (includeFdMap) {
            // Single ls process over all fd dirs (fast: ~200ms for ~1000 procs / 36k fds);
            // grep keeps only "/proc/<pid>/fd:" headers and socket lines for the inode -> pid map.
            sb.append("echo \"###M\"; ls -l /proc/[0-9]*/fd 2>/dev/null | grep -E '/proc/[0-9]+/fd:\$|-> socket:\\['\n")
        }
        return sb.toString().trimEnd()
    }

    /** Live device telemetry: memory, cpu, cpufreq, thermal, selinux. */
    val device: String = """
        echo "###MEM"; head -n 30 /proc/meminfo 2>/dev/null
        echo "###STAT"; grep '^cpu' /proc/stat 2>/dev/null
        echo "###LOAD"; cat /proc/loadavg 2>/dev/null
        echo "###UP"; cat /proc/uptime 2>/dev/null
        echo "###CPUF"
        n=0
        for d in /sys/devices/system/cpu/cpufreq/policy*; do
          [ -d "${'$'}d" ] || continue
          n=${'$'}((n+1))
          echo "F|${'$'}d|${'$'}(cat ${'$'}d/related_cpus 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_cur_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_min_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_max_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_governor 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_available_governors 2>/dev/null)|${'$'}(cat ${'$'}d/cpuinfo_max_freq 2>/dev/null)"
        done
        if [ "${'$'}n" = "0" ]; then
          for d in /sys/devices/system/cpu/cpu[0-9]*/cpufreq; do
            [ -d "${'$'}d" ] || continue
            echo "F|${'$'}d||${'$'}(cat ${'$'}d/scaling_cur_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_min_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_max_freq 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_governor 2>/dev/null)|${'$'}(cat ${'$'}d/scaling_available_governors 2>/dev/null)|${'$'}(cat ${'$'}d/cpuinfo_max_freq 2>/dev/null)"
          done
        fi
        echo "###NCPU"; ls -d /sys/devices/system/cpu/cpu[0-9]* 2>/dev/null | wc -l
        echo "###THERM"
        for z in /sys/class/thermal/thermal_zone*; do t=${'$'}(cat ${'$'}z/temp 2>/dev/null); ty=${'$'}(cat ${'$'}z/type 2>/dev/null); [ -n "${'$'}t" ] && echo "Z|${'$'}ty|${'$'}t"; done
        echo "###SEL"; getenforce 2>/dev/null
    """.trimIndent()
}
