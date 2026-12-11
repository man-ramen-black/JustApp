package com.black.core.bluetooth

import com.black.test.BaseTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [HidRemoteKey]의 키별 보고 ID·바이트와 보고 설명자 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class HidRemoteKeyTest : BaseTest() {

    /**
     * 켜기·끄기가 System Control 보고의 비트로 바뀌는지 검증
     *
     * Given: WAKE_UP, SLEEP
     * When: pressedReport
     * Then: 보고 ID 1, Wake Up 0x04, Sleep 0x02
     */
    @Test
    fun test_01_systemControlKeysUseBits() {
        /** Given / When / Then **/
        assertEquals(1, HidRemoteKey.WAKE_UP.report.id)
        assertArrayEquals(byteArrayOf(0x04), HidRemoteKey.WAKE_UP.pressedReport())
        assertArrayEquals(byteArrayOf(0x02), HidRemoteKey.SLEEP.pressedReport())
    }

    /**
     * Consumer 키가 16비트 사용 코드를 리틀 엔디언으로 보내는지 검증
     *
     * Given: HOME(0x223), POWER(0x30)
     * When: pressedReport
     * Then: 보고 ID 2, [0x23, 0x02], [0x30, 0x00]
     */
    @Test
    fun test_02_consumerKeysUseLittleEndianUsage() {
        /** Given / When / Then **/
        assertEquals(2, HidRemoteKey.HOME.report.id)
        assertArrayEquals(byteArrayOf(0x23, 0x02), HidRemoteKey.HOME.pressedReport())
        assertArrayEquals(byteArrayOf(0x30, 0x00), HidRemoteKey.POWER.pressedReport())
    }

    /**
     * 방향·확인 키가 Keyboard 보고의 키 코드 한 바이트로 바뀌는지 검증
     *
     * Given: UP, ENTER
     * When: pressedReport
     * Then: 보고 ID 3, [0x52], [0x28]
     */
    @Test
    fun test_03_keyboardKeysUseKeyCode() {
        /** Given / When / Then **/
        assertEquals(3, HidRemoteKey.UP.report.id)
        assertArrayEquals(byteArrayOf(0x52), HidRemoteKey.UP.pressedReport())
        assertArrayEquals(byteArrayOf(0x28), HidRemoteKey.ENTER.pressedReport())
    }

    /**
     * 모든 키의 눌림 보고와 뗌 보고 길이가 보고 크기와 같고 뗌 보고는 모두 0인지 검증
     *
     * Given: HidRemoteKey 전체
     * When: pressedReport, report.releasedReport
     * Then: 길이가 report.size, 뗌 보고 바이트 모두 0
     */
    @Test
    fun test_04_reportSizesMatch() {
        /** Given / When / Then **/
        HidRemoteKey.entries.forEach { key ->
            assertEquals(key.name, key.report.size, key.pressedReport().size)
            assertEquals(key.name, key.report.size, key.report.releasedReport().size)
            assertTrue(key.name, key.report.releasedReport().all { it == 0.toByte() })
        }
    }

    /**
     * 보고 설명자가 세 보고 ID를 모두 선언하는지 검증
     *
     * Given: REPORT_DESCRIPTOR
     * When: 보고 ID 항목(0x85, id) 검색
     * Then: 길이 79바이트, ID 1·2·3 선언 포함
     */
    @Test
    fun test_05_descriptorDeclaresEveryReport() {
        /** Given **/
        val descriptor = HidRemoteKey.REPORT_DESCRIPTOR.toList()

        /** When **/
        val declaredIds = descriptor.windowed(2).filter { it[0] == 0x85.toByte() }.map { it[1].toInt() }

        /** Then **/
        assertEquals(79, descriptor.size)
        assertEquals(listOf(1, 2, 3), declaredIds)
    }
}
