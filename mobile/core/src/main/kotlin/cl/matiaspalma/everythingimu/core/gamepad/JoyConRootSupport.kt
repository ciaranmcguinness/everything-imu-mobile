package cl.matiaspalma.everythingimu.core.gamepad

import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Best-effort root assist for original Joy-Con / Switch Pro Controller support.
 *
 * Android can forward Joy-Con motion only after the kernel's Nintendo HID driver
 * exposes the controller as an InputDevice with accelerometer and gyroscope
 * sensors. Some vendor kernels ship `hid-nintendo` as a loadable module but do
 * not load it for Bluetooth Classic devices, or leave already-connected pads on
 * `hid-generic`. When the user has root, this helper asks `su` to load the
 * module and rebind matching Nintendo HID devices to it. If the driver is built
 * in, missing, root is unavailable, or the phone exposes no HID sysfs nodes,
 * callers still fall back to the normal non-root InputDevice path.
 */
object JoyConRootSupport {
    private const val TAG = "JoyConRootSupport"
    private const val TIMEOUT_SECONDS = 8L

    private val originalNintendoProductIds = setOf(
        0x2006, // Joy-Con (L)
        0x2007, // Joy-Con (R)
        0x2009, // Switch Pro Controller
    )

    fun isOriginalNintendoPad(vendorId: Int, productId: Int): Boolean =
        vendorId == 0x057E && productId in originalNintendoProductIds

    fun moduleLoadScript(modulePaths: List<String> = defaultModulePaths()): String {
        val quotedPaths = modulePaths.joinToString(" ") { shellQuote(it) }
        return """
            loaded() { [ -d /sys/module/hid_nintendo ] || [ -d /sys/module/hid-nintendo ]; }
            loaded || { command -v modprobe >/dev/null 2>&1 && (modprobe hid-nintendo 2>/dev/null || modprobe hid_nintendo 2>/dev/null); }
            if ! loaded; then
              for m in $quotedPaths; do
                [ -f "${'$'}m" ] && insmod "${'$'}m" 2>/dev/null && break
              done
            fi
            loaded || exit 1
            for dev in /sys/bus/hid/devices/0005:0000057E:00002006.* /sys/bus/hid/devices/0005:0000057E:00002007.* /sys/bus/hid/devices/0005:0000057E:00002009.*; do
              [ -e "${'$'}dev" ] || continue
              name="${'$'}{dev##*/}"
              if [ -L "${'$'}dev/driver" ]; then
                current="${'$'}(basename "${'$'}(readlink "${'$'}dev/driver")")"
                [ "${'$'}current" = hid-nintendo ] || [ "${'$'}current" = hid_nintendo ] || echo "${'$'}name" > "${'$'}dev/driver/unbind" 2>/dev/null || true
              fi
              [ -e /sys/bus/hid/drivers/hid-nintendo/bind ] && echo "${'$'}name" > /sys/bus/hid/drivers/hid-nintendo/bind 2>/dev/null || true
              [ -e /sys/bus/hid/drivers/hid_nintendo/bind ] && echo "${'$'}name" > /sys/bus/hid/drivers/hid_nintendo/bind 2>/dev/null || true
            done
            exit 0
        """.trimIndent()
    }

    fun tryLoadHidNintendo(): Boolean {
        val script = moduleLoadScript()
        return try {
            val process = ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                Log.w(TAG, "timed out while asking root to load hid-nintendo")
                false
            } else {
                val ok = process.exitValue() == 0
                if (!ok && output.isNotBlank()) Log.w(TAG, "hid-nintendo root load failed: $output")
                ok
            }
        } catch (t: Throwable) {
            Log.i(TAG, "root hid-nintendo load unavailable", t)
            false
        }
    }

    private fun defaultModulePaths(): List<String> = listOf(
        "/vendor/lib/modules/hid-nintendo.ko",
        "/vendor/lib/modules/hid_nintendo.ko",
        "/system/lib/modules/hid-nintendo.ko",
        "/system/lib/modules/hid_nintendo.ko",
        "/lib/modules/hid-nintendo.ko",
        "/lib/modules/hid_nintendo.ko",
    ) + File("/vendor/lib/modules").listFiles { f ->
        f.name == "hid-nintendo.ko" || f.name == "hid_nintendo.ko"
    }.orEmpty().map { it.absolutePath }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
