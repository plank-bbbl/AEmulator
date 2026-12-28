package app.aemu.core

import java.io.File

/**
 * Android16VM KSU Root mode.
 *
 * The guest has no real kernel of its own (the engine emulates binder and guest ids), so KernelSU's
 * kernel module cannot load here. This is the user-space equivalent: when the mode is on, the engine
 * (native/guest64 run64.c, AEMU64_KSU=1) elevates an exec of su/ksud to guest uid 0, and this object
 * lays down the familiar KernelSU file layout in the guest before boot:
 *
 *   /system/bin/su, /system/xbin/su   su shim (su, su -c cmd, su root -c cmd, su -v)
 *   /data/adb/ksu/bin/ksud            ksud shim (version / debug / module helpers)
 *   /data/adb/modules/                module directory (post-fs-data.sh / service.sh are run by ksud)
 *   /data/adb/ksu/allowlist           packages allowed root (one per line; empty = allow all in the VM)
 *
 * Turning the mode off removes the shims we installed (recognised by their marker) and leaves
 * /data/adb untouched. The host phone is never rooted; root exists only inside the guest.
 */
object KsuRoot {
    private const val MARKER = "# Android16VM KSU Root mode"

    private val SU = """
        |#!/system/bin/sh
        |$MARKER
        |export PATH=/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin:${'$'}PATH
        |export HOME=/data
        |while [ ${'$'}# -gt 0 ]; do
        |  case "${'$'}1" in
        |    -v|--version) echo "KernelSU (Android16VM compat)"; exit 0 ;;
        |    -V) echo "ksu"; exit 0 ;;
        |    -c) shift; exec /system/bin/sh -c "${'$'}1" ;;
        |    -l|-m|-p|--login|--preserve-environment|-|root|0) shift ;;
        |    --) shift; break ;;
        |    -*) shift ;;
        |    *) break ;;
        |  esac
        |done
        |if [ ${'$'}# -gt 0 ]; then exec /system/bin/sh -c "${'$'}*"; fi
        |exec /system/bin/sh
        |""".trimMargin()

    private val KSUD = """
        |#!/system/bin/sh
        |$MARKER
        |export PATH=/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin:${'$'}PATH
        |case "${'$'}1" in
        |  -V|--version|version) echo "ksud (Android16VM compat)"; exit 0 ;;
        |  debug)
        |    case "${'$'}2" in
        |      version) echo "KernelSU (Android16VM compat)"; exit 0 ;;
        |      set-manager) echo "manager is not needed in Android16VM KSU mode"; exit 0 ;;
        |      *) echo "ksud debug: ${'$'}2 not supported in the VM"; exit 0 ;;
        |    esac ;;
        |  post-fs-data|services|boot-completed)
        |    for m in /data/adb/modules/*/; do
        |      [ -d "${'$'}m" ] || continue
        |      [ -f "${'$'}m/disable" ] && continue
        |      case "${'$'}1" in
        |        post-fs-data) [ -f "${'$'}m/post-fs-data.sh" ] && /system/bin/sh "${'$'}m/post-fs-data.sh" ;;
        |        services) [ -f "${'$'}m/service.sh" ] && /system/bin/sh "${'$'}m/service.sh" & ;;
        |        boot-completed) [ -f "${'$'}m/boot-completed.sh" ] && /system/bin/sh "${'$'}m/boot-completed.sh" & ;;
        |      esac
        |    done
        |    exit 0 ;;
        |  module)
        |    case "${'$'}2" in
        |      list) ls /data/adb/modules 2>/dev/null; exit 0 ;;
        |      *) echo "install modules by unzipping them into /data/adb/modules/<id>"; exit 0 ;;
        |    esac ;;
        |  *) echo "usage: ksud {version|debug|post-fs-data|services|boot-completed|module list}"; exit 0 ;;
        |esac
        |""".trimMargin()

    /** Install or remove the KSU layout in the guest root. Called on every boot, before services start. */
    fun apply(root: File, enabled: Boolean, log: (String) -> Unit) {
        runCatching {
            val suPaths = listOf("system/bin/su", "system/xbin/su", "system/bin/ksud")
            if (!enabled) {
                var removed = 0
                for (p in suPaths) {
                    val f = File(root, p)
                    if (f.isFile && runCatching { f.readText().contains(MARKER) }.getOrDefault(false)) {
                        if (f.delete()) removed++
                    }
                }
                if (removed > 0) log("KSU Root mode off: removed $removed shim(s)")
                return
            }
            for (p in suPaths) {
                val f = File(root, p)
                // never clobber a firmware's own su/ksud
                if (f.isFile && !runCatching { f.readText().contains(MARKER) }.getOrDefault(false)) {
                    log("KSU Root mode: keeping firmware's own /$p")
                    continue
                }
                f.parentFile?.mkdirs()
                f.writeText(if (p.endsWith("ksud")) KSUD else SU)
                f.setExecutable(true, false)
                f.setReadable(true, false)
            }
            val adb = File(root, "data/adb")
            File(adb, "ksu/bin").mkdirs()
            File(adb, "modules").mkdirs()
            File(adb, "ksu/log").mkdirs()
            val ksud = File(adb, "ksu/bin/ksud")
            ksud.writeText(KSUD)
            ksud.setExecutable(true, false)
            ksud.setReadable(true, false)
            val allow = File(adb, "ksu/allowlist")
            if (!allow.isFile) allow.writeText("# one package per line; empty = every guest app may use su\n")
            val readme = File(adb, "ksu/README-Android16VM.txt")
            if (!readme.isFile) readme.writeText(
                "Android16VM KSU Root mode\n" +
                    "su runs as guest uid 0. Modules: unzip into /data/adb/modules/<id>/\n" +
                    "(post-fs-data.sh, service.sh, boot-completed.sh are run by ksud).\n" +
                    "This is a user-space KernelSU-compatible layout: the guest has no real\n" +
                    "kernel, so there is no KernelSU kernel module and the host is not rooted.\n"
            )
            log("KSU Root mode on: su/ksud -> guest uid 0, /data/adb layout ready")
        }.onFailure { log("KSU Root mode: ${it.message}") }
    }
}
