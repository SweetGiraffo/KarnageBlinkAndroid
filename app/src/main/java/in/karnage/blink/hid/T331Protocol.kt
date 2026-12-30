package `in`.karnage.blink.hid

import `in`.karnage.blink.model.LightingSettings
import `in`.karnage.blink.model.MouseProfile
import kotlin.math.roundToInt

/**
 * Byte-exact 33-byte T331 HID protocol reverse-engineered from Karnage-Blink.exe
 * and verified live against VID 249A:5C2F (2.4GHz) / VID 248A:5D2E (USB).
 */
object T331Protocol {
    const val USB_VID = 0x248A
    const val USB_PID = 0x5D2E
    const val RF_VID = 0x249A
    const val RF_PID = 0x5C2F
    const val BLE_VID = 0x248A
    const val BLE_PID = 0x8266

    const val REPORT_SIZE = 33 // 0x21 bytes (Report ID 0x00 + 32)

    const val CMD_SET_REPORT_RATE: Byte = 0x02
    const val CMD_SET_DPI: Byte = 0x03
    const val CMD_SET_DPI_COLOR: Byte = 0x04
    const val CMD_SET_LIGHT_MODE: Byte = 0x05
    const val CMD_SET_SLEEP: Byte = 0x07
    const val CMD_SET_KEYS: Byte = 0x09
    const val CMD_RESTORE_FACTORY: Byte = 0x0F
    const val CMD_GET_INFO: Byte = 0x10
    const val NOTIFY_DPI_CHANGED: Byte = 0xC2.toByte()

    val AVAILABLE_KEY_FUNCTIONS = listOf(
        "Left-Click",
        "Right-Click",
        "Middle-Click",
        "Forward",
        "Backward",
        "Double-Click",
        "Triple Fire",
        "DPI Loop",
        "DPI +",
        "DPI -",
        "Scroll Up",
        "Scroll Down",
        "Play/Pause",
        "Volume +",
        "Volume -",
        "Mute",
        "Next Track",
        "Previous Track",
        "Disable Key",
    )

    fun buildPacket(cmd: Byte, rwFlag: Byte, lenTag: Byte, payload: ByteArray = ByteArray(0)): ByteArray {
        val buf = ByteArray(REPORT_SIZE)
        buf[0] = 0x00
        buf[1] = cmd
        buf[2] = 0x00
        buf[3] = rwFlag
        buf[4] = lenTag

        val copyLen = minOf(payload.size, REPORT_SIZE - 5)
        System.arraycopy(payload, 0, buf, 5, copyLen)

        var sum = 0
        for (i in 5..31) sum += buf[i].toInt() and 0xFF
        buf[32] = (sum and 0xFF).toByte()
        return buf
    }

    fun getDeviceInfo(): ByteArray = buildPacket(CMD_GET_INFO, 0x00, 0x00)

    fun setReportRate(hz: Int): ByteArray {
        val code: Byte = when (hz) {
            125 -> 0
            250 -> 1
            500 -> 2
            else -> 3
        }
        return buildPacket(CMD_SET_REPORT_RATE, 0x01, 0x01, byteArrayOf(code))
    }

    fun setDpi(profile: MouseProfile): ByteArray {
        val payload = ByteArray(25)
        val active = profile.activeDpiIndex.coerceIn(0, 5)
        val count = profile.dpiCount.coerceIn(1, 6)
        payload[0] = (((active and 0x0F) shl 4) or (count and 0x0F)).toByte()

        for (i in 0 until minOf(6, profile.dpiStages.size)) {
            val v = profile.dpiStages[i].value.coerceIn(50, 24000)
            val off = 1 + i * 4
            payload[off] = (v and 0xFF).toByte()
            payload[off + 1] = ((v shr 8) and 0xFF).toByte()
            payload[off + 2] = (v and 0xFF).toByte()
            payload[off + 3] = ((v shr 8) and 0xFF).toByte()
        }
        return buildPacket(CMD_SET_DPI, 0x01, 0x25, payload)
    }

    fun setDpiColors(profile: MouseProfile): ByteArray {
        val payload = ByteArray(18)
        for (i in 0 until minOf(6, profile.dpiStages.size)) {
            val c = profile.dpiStages[i].colorHex
            payload[i * 3] = ((c shr 16) and 0xFF).toByte()
            payload[i * 3 + 1] = ((c shr 8) and 0xFF).toByte()
            payload[i * 3 + 2] = (c and 0xFF).toByte()
        }
        return buildPacket(CMD_SET_DPI_COLOR, 0x01, 0x12, payload)
    }

    fun setLighting(lighting: LightingSettings): ByteArray {
        val r = ((lighting.colorHex shr 16) and 0xFF).toByte()
        val g = ((lighting.colorHex shr 8) and 0xFF).toByte()
        val b = (lighting.colorHex and 0xFF).toByte()
        val bright = (lighting.brightness / 25.0).roundToInt().coerceIn(1, 4)
        val speed = (lighting.speed / 25.0).roundToInt().coerceIn(1, 4)
        val packed = (((bright and 0x0F) shl 4) or (speed and 0x0F)).toByte()

        val (lenTag, payload) = when (lighting.effect) {
            "Breathing" -> {
                val p = ByteArray(24)
                p[0] = 0x02
                p[1] = packed
                p[2] = 0x07
                for (i in 0 until 7) {
                    p[3 + i * 3] = r
                    p[3 + i * 3 + 1] = g
                    p[3 + i * 3 + 2] = b
                }
                0x18.toByte() to p
            }
            "Static" -> 0x05.toByte() to byteArrayOf(0x03, packed, r, g, b)
            "Neon" -> 0x02.toByte() to byteArrayOf(0x04, packed)
            else -> 0x02.toByte() to byteArrayOf(0x05, 0x00)
        }
        return buildPacket(CMD_SET_LIGHT_MODE, 0x01, lenTag, payload)
    }

    fun setSleep(profile: MouseProfile): ByteArray {
        val units = (profile.sleepMinutes * 6).coerceIn(1, 255).toByte()
        val wake = if (profile.moveToWake) 1.toByte() else 0.toByte()
        return buildPacket(CMD_SET_SLEEP, 0x01, 0x04, byteArrayOf(units, wake, 0x00, 0x08))
    }

    fun setKeyMappings(profile: MouseProfile): ByteArray {
        val payload = ByteArray(18)
        for (i in 0 until minOf(6, profile.keys.size)) {
            val kb = profile.keys[i]
            val slot = when (kb.id) {
                1 -> 0
                2 -> 1
                3 -> 2
                4 -> 4 // Forward = hardware slot 4
                5 -> 3 // Backward = hardware slot 3
                6 -> 5
                else -> i
            }
            val (b0, b1, b2) = mapKeyFunction(kb.function)
            val off = slot * 3
            payload[off] = b0
            payload[off + 1] = b1
            payload[off + 2] = b2
        }
        return buildPacket(CMD_SET_KEYS, 0x01, 0x0F, payload)
    }

    fun restoreFactory(): ByteArray = buildPacket(CMD_RESTORE_FACTORY, 0x01, 0x01, byteArrayOf(0xFF.toByte()))

    private fun mapKeyFunction(fn: String): Triple<Byte, Byte, Byte> = when (fn) {
        "Left-Click" -> Triple(0x10, 0x01, 0x00)
        "Right-Click" -> Triple(0x10, 0x02, 0x00)
        "Middle-Click" -> Triple(0x10, 0x04, 0x00)
        "Forward" -> Triple(0x10, 0x10, 0x00)
        "Backward" -> Triple(0x10, 0x08, 0x00)
        "Double-Click" -> Triple(0x30, 0x32, 0x03)
        "Scroll Up" -> Triple(0x20, 0x01, 0x00)
        "Scroll Down" -> Triple(0x20, 0xFF.toByte(), 0x00)
        "DPI Loop" -> Triple(0x40, 0x01, 0x00)
        "DPI +" -> Triple(0x40, 0x02, 0x00)
        "DPI -" -> Triple(0x40, 0x03, 0x00)
        "Triple Fire" -> Triple(0x60, 0x04, 0x01)
        "Disable Key" -> Triple(0x00, 0x00, 0x00)
        "Play/Pause" -> Triple(0x80.toByte(), 0xCD.toByte(), 0x00)
        "Previous Track" -> Triple(0x80.toByte(), 0xB6.toByte(), 0x00)
        "Next Track" -> Triple(0x80.toByte(), 0xB5.toByte(), 0x00)
        "Volume +" -> Triple(0x80.toByte(), 0xE9.toByte(), 0x00)
        "Volume -" -> Triple(0x80.toByte(), 0xEA.toByte(), 0x00)
        "Mute" -> Triple(0x80.toByte(), 0xE2.toByte(), 0x00)
        else -> Triple(0x10, 0x01, 0x00)
    }

    data class InfoReply(val id: String, val fwText: String, val isCharging: Boolean, val batteryPercent: Int)

    fun parseInfoReply(rx: ByteArray): InfoReply? {
        if (rx.size < 16 || rx[1] != CMD_GET_INFO || rx[2] != 0x00.toByte()) return null
        val id = String(rx, 5, 4, Charsets.US_ASCII).trimEnd('\u0000')
        val fw = "%02X.%02X.%02X".format(rx[9], rx[10], rx[11])
        val charging = rx[13].toInt() != 0
        val bat = (rx[14].toInt() and 0xFF).coerceIn(0, 100)
        return InfoReply(id, fw, charging, bat)
    }

    fun parseDpiNotify(rx: ByteArray): Pair<Int, Int>? {
        if (rx.size < 3 || rx[1] != NOTIFY_DPI_CHANGED) return null
        val v = rx[2].toInt() and 0xFF
        val stageIdx = (v shr 4) and 0x0F
        val count = v and 0x0F
        return if (count in 1..6 && stageIdx < count) stageIdx to count else null
    }
}
