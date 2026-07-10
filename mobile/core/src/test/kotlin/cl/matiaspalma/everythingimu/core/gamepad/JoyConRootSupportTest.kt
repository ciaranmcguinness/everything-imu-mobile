package cl.matiaspalma.everythingimu.core.gamepad

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyConRootSupportTest {

    @Test
    fun identifiesOriginalNintendoPads() {
        assertTrue(JoyConRootSupport.isOriginalNintendoPad(0x057E, 0x2006))
        assertTrue(JoyConRootSupport.isOriginalNintendoPad(0x057E, 0x2007))
        assertTrue(JoyConRootSupport.isOriginalNintendoPad(0x057E, 0x2009))
        assertFalse(JoyConRootSupport.isOriginalNintendoPad(0x057E, 0x2019))
        assertFalse(JoyConRootSupport.isOriginalNintendoPad(0x054C, 0x0CE6))
    }

    @Test
    fun moduleLoadScriptQuotesPathsAndTriesKnownLoaders() {
        val script = JoyConRootSupport.moduleLoadScript(
            listOf("/vendor/lib/modules/hid-nintendo.ko", "/tmp/has space/hid_nintendo.ko"),
        )
        assertTrue(script.contains("modprobe hid-nintendo"))
        assertTrue(script.contains("modprobe hid_nintendo"))
        assertTrue(script.contains("insmod \"$" + "m\""))
        assertTrue(script.contains("0005:0000057E:00002006"))
        assertTrue(script.contains("/sys/bus/hid/drivers/hid-nintendo/bind"))
        assertTrue(script.contains("'/tmp/has space/hid_nintendo.ko'"))
    }
}
