package com.black.feature.usagelog.ui

import com.black.core.util.InstalledAppResolver
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.RemovalReason
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.feature.usagelog.model.StoredUsageLogRecord
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [UsageLogRecordItemMapper]의 알림 제거 기록 앱 이름 결정과 다른 기록의 빈 이름 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogRecordItemMapperTest : BaseTest() {

    @MockK
    lateinit var installedAppResolver: InstalledAppResolver

    private lateinit var mapper: UsageLogRecordItemMapper

    @Before
    fun setUp() {
        every { installedAppResolver.cachedLabel(any()) } answers { "라벨_" + firstArg<String>() }
        mapper = UsageLogRecordItemMapper(installedAppResolver)
    }

    /**
     * 같은 key 알림 게시 기록의 앱 이름을 쓰는지 검증
     *
     * Given: 알림 제거 기록과 같은 key의 알림 게시 기록(appName "게시앱")
     * When: 두 기록을 변환
     * Then: 제거 기록 항목의 appLabel이 "게시앱", cachedLabel 미호출
     */
    @Test
    fun test_01_removedRecordUsesPostedAppName() = runTest {
        /** Given **/
        val posted = NotificationPostedRecord(key = "k1", packageName = "com.fake", appName = "게시앱", time = 1_000L)
        val removed = NotificationRemovedRecord(key = "k1", packageName = "com.fake", time = 2_000L, reason = RemovalReason.CLICK)

        /** When **/
        val items = mapper.map(listOf(StoredUsageLogRecord(2L, removed), StoredUsageLogRecord(1L, posted)))

        /** Then **/
        assertEquals(listOf(UsageLogRecordItem(2L, removed, "게시앱"), UsageLogRecordItem(1L, posted)), items)
        verify(exactly = 0) { installedAppResolver.cachedLabel(any()) }
    }

    /**
     * 게시 기록이 없으면 패키지별 기억 이름을 쓰는지 검증
     *
     * Given: 같은 key 게시 기록이 없는 알림 제거 기록
     * When: 변환
     * Then: appLabel이 cachedLabel 결과
     */
    @Test
    fun test_02_removedRecordFallsBackToCachedLabel() = runTest {
        /** Given **/
        val removed = NotificationRemovedRecord(key = "k1", packageName = "com.fake", time = 2_000L, reason = RemovalReason.DISMISS)

        /** When **/
        val items = mapper.map(listOf(StoredUsageLogRecord(2L, removed)))

        /** Then **/
        assertEquals("라벨_com.fake", items.single().appLabel)
    }

    /**
     * 알림 제거 외 기록은 앱 이름이 비는지 검증
     *
     * Given: 화면 켜짐 기록과 알림 게시 기록
     * When: 변환
     * Then: 두 항목 모두 appLabel null
     */
    @Test
    fun test_03_otherRecordsHaveNullLabel() = runTest {
        /** Given **/
        val screenOn = ScreenOnRecord(time = 1_000L)
        val posted = NotificationPostedRecord(key = "k1", packageName = "com.fake", appName = "게시앱", time = 2_000L)

        /** When **/
        val items = mapper.map(listOf(StoredUsageLogRecord(1L, screenOn), StoredUsageLogRecord(2L, posted)))

        /** Then **/
        assertNull(items[0].appLabel)
        assertNull(items[1].appLabel)
    }
}
