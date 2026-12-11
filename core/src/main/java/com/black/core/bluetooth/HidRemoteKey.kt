package com.black.core.bluetooth

/**
 * 리모컨 키 입력을 담는 HID 보고 종류
 *
 * 보고 ID와 바이트 수는 [HidRemoteKey.REPORT_DESCRIPTOR]의 선언과 맞춤.
 */
enum class HidReport(val id: Int, val size: Int) {
    /** Generic Desktop System Control(Power Down·Sleep·Wake Up 각 1비트) */
    SYSTEM_CONTROL(1, 1),

    /** Consumer Control 16비트 사용 코드 하나 */
    CONSUMER(2, 2),

    /** Keyboard 키 코드 하나 */
    KEYBOARD(3, 1);

    /** 모든 키를 뗀 보고 */
    fun releasedReport(): ByteArray = ByteArray(size)
}

/**
 * 리모컨 키와 HID 보고의 대응
 *
 * 리눅스 HID 입력 대응 기준으로 Android TV 기기가 받는 키: System Control은 `KEYCODE_WAKEUP`·`KEYCODE_SLEEP`,
 * Consumer는 `POWER`·`HOME`·`BACK`·`MENU`·볼륨·`MEDIA_PLAY_PAUSE`, Keyboard는 `DPAD_*`·`ENTER`.
 * 잠든 미박스는 System Control Wake Up으로 깨어남.
 */
enum class HidRemoteKey(val report: HidReport, private val usage: Int) {
    WAKE_UP(HidReport.SYSTEM_CONTROL, 0x83),
    SLEEP(HidReport.SYSTEM_CONTROL, 0x82),
    POWER(HidReport.CONSUMER, 0x30),
    HOME(HidReport.CONSUMER, 0x223),
    BACK(HidReport.CONSUMER, 0x224),
    MENU(HidReport.CONSUMER, 0x40),
    VOLUME_UP(HidReport.CONSUMER, 0xE9),
    VOLUME_DOWN(HidReport.CONSUMER, 0xEA),
    MUTE(HidReport.CONSUMER, 0xE2),
    PLAY_PAUSE(HidReport.CONSUMER, 0xCD),
    UP(HidReport.KEYBOARD, 0x52),
    DOWN(HidReport.KEYBOARD, 0x51),
    LEFT(HidReport.KEYBOARD, 0x50),
    RIGHT(HidReport.KEYBOARD, 0x4F),
    ENTER(HidReport.KEYBOARD, 0x28);

    /** 이 키를 누른 보고 바이트 */
    fun pressedReport(): ByteArray = when (report) {
        // 사용 코드 0x81부터 한 비트씩
        HidReport.SYSTEM_CONTROL -> byteArrayOf((1 shl (usage - SYSTEM_CONTROL_FIRST_USAGE)).toByte())
        HidReport.CONSUMER -> byteArrayOf((usage and 0xFF).toByte(), (usage shr 8).toByte())
        HidReport.KEYBOARD -> byteArrayOf(usage.toByte())
    }

    companion object {
        private const val SYSTEM_CONTROL_FIRST_USAGE = 0x81

        /**
         * System Control·Consumer Control·Keyboard 세 보고를 담은 HID 보고 설명자
         *
         * HID 호스트(미박스 Android 9)는 첫 HID 연결 당시 읽은 설명자를 페어링이 유지되는 동안 계속 씀.
         * 설명자를 바꾸면 이미 페어링한 호스트에서는 새 보고가 무시되므로 양쪽 페어링을 지우고 다시 페어링해야 함.
         */
        val REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
            // System Control(보고 ID 1): Power Down·Sleep·Wake Up 3비트와 채움 5비트
            0x05, 0x01, // Usage Page (Generic Desktop)
            0x09, 0x80.toByte(), // Usage (System Control)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), 0x01, // Report ID 1
            0x15, 0x00, // Logical Minimum 0
            0x25, 0x01, // Logical Maximum 1
            0x75, 0x01, // Report Size 1
            0x95.toByte(), 0x03, // Report Count 3
            0x09, 0x81.toByte(), // Usage (System Power Down)
            0x09, 0x82.toByte(), // Usage (System Sleep)
            0x09, 0x83.toByte(), // Usage (System Wake Up)
            0x81.toByte(), 0x02, // Input (Data, Variable, Absolute)
            0x95.toByte(), 0x05, // Report Count 5
            0x81.toByte(), 0x03, // Input (Constant)
            0xC0.toByte(), // End Collection
            // Consumer Control(보고 ID 2): 16비트 사용 코드 하나
            0x05, 0x0C, // Usage Page (Consumer)
            0x09, 0x01, // Usage (Consumer Control)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), 0x02, // Report ID 2
            0x15, 0x00, // Logical Minimum 0
            0x26, 0xFF.toByte(), 0x03, // Logical Maximum 0x3FF
            0x19, 0x00, // Usage Minimum 0
            0x2A, 0xFF.toByte(), 0x03, // Usage Maximum 0x3FF
            0x75, 0x10, // Report Size 16
            0x95.toByte(), 0x01, // Report Count 1
            0x81.toByte(), 0x00, // Input (Data, Array, Absolute)
            0xC0.toByte(), // End Collection
            // Keyboard(보고 ID 3): 키 코드 하나
            0x05, 0x01, // Usage Page (Generic Desktop)
            0x09, 0x06, // Usage (Keyboard)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), 0x03, // Report ID 3
            0x05, 0x07, // Usage Page (Keyboard)
            0x15, 0x00, // Logical Minimum 0
            0x25, 0x65, // Logical Maximum 0x65
            0x19, 0x00, // Usage Minimum 0
            0x29, 0x65, // Usage Maximum 0x65
            0x75, 0x08, // Report Size 8
            0x95.toByte(), 0x01, // Report Count 1
            0x81.toByte(), 0x00, // Input (Data, Array, Absolute)
            0xC0.toByte(), // End Collection
        )
    }
}
