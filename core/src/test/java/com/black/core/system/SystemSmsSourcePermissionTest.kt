package com.black.core.system

import android.Manifest
import android.content.Context
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [SystemSmsSource]의 문자 읽기 권한에 따른 조회 결과, 커서를 받지 못한 경우의 실패 처리 검증
 *
 * 실제 문자 저장소 조회는 기기가 필요해 앱 계측 테스트 `SystemSmsSourceTest`가 맡고, 여기서는 가짜 제공자로 커서 유무만 바꿈.
 */
@Config(sdk = [34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SystemSmsSourcePermissionTest : BaseTest() {

    private val context: Context = RuntimeEnvironment.getApplication()

    /**
     * 문자 읽기 권한이 거부되면 null인지 검증
     *
     * Given: READ_SMS 거부
     * When: query 호출
     * Then: null
     */
    @Test
    fun test_01_smsPermissionDeniedReturnsNull() = runTest {
        /** Given **/
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_SMS)

        /** When **/
        val messages = SystemSmsSource(context).query(0, 10_000)

        /** Then **/
        assertNull(messages)
    }

    /**
     * 문자 읽기 권한이 있어도 문자 저장소가 커서를 주지 않으면 빈 목록이 아니라 조회 실패(null)인지 검증
     *
     * Given: READ_SMS 허용, READ_CONTACTS 거부, 문자 저장소 제공자가 없어 조회 커서가 null
     * When: query 호출
     * Then: null
     */
    @Test
    fun test_02_nullCursorReturnsNull() = runTest {
        /** Given **/
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_SMS)
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS)

        /** When **/
        val messages = SystemSmsSource(context).query(0, 10_000)

        /** Then **/
        assertNull(messages)
    }

    /**
     * 가짜 문자 저장소 제공자
     *
     * SMS 표는 비어 있고 MMS 표에는 받은 MMS 한 건(_id 5, 1초)이 있으며, [partCursorMissing]이면 파트 조회에 커서를 주지 않음.
     */
    class FakeMessageProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = when {
            uri.authority == "sms" -> MatrixCursor(projection)
            uri.path == "/part" -> if (partCursorMissing) null else textPartCursor(projection)
            uri.lastPathSegment == "addr" -> MatrixCursor(projection).apply { addRow(arrayOf<Any?>("010", SmsMessageRules.MMS_ADDRESS_FROM)) }
            else -> MatrixCursor(projection).apply {
                addRow(arrayOf<Any?>(5L, SmsMessageRules.MMS_BOX_INBOX, SmsMessageRules.MMS_TYPE_RETRIEVE_CONF, 1L, null, null))
            }
        }

        private fun textPartCursor(projection: Array<out String>?) = MatrixCursor(projection).apply {
            addRow(arrayOf<Any?>(1L, "text/plain", "본문", null, null))
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

        companion object {
            var partCursorMissing = false
        }
    }

    /**
     * MMS 파트를 읽지 못하면 그 문자만 덜 읽음으로 담고, 다 읽으면 완전한 문자로 담는지 검증
     *
     * Given: READ_SMS 허용, 가짜 SMS·MMS 제공자, 파트 커서를 주지 않는 경우와 주는 경우
     * When: 각각 query 호출
     * Then: 파트 커서가 없으면 complete false·본문 null·상대 010, 있으면 complete true·본문 "본문"
     */
    @Test
    fun test_03_mmsPartFailureMarksIncomplete() = runTest {
        /** Given **/
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_SMS)
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS)
        Robolectric.setupContentProvider(FakeMessageProvider::class.java, "sms")
        Robolectric.setupContentProvider(FakeMessageProvider::class.java, "mms")

        /** When **/
        FakeMessageProvider.partCursorMissing = true
        val withoutParts = SystemSmsSource(context).query(0, 10_000)
        FakeMessageProvider.partCursorMissing = false
        val withParts = SystemSmsSource(context).query(0, 10_000)

        /** Then **/
        val incomplete = withoutParts!!.single()
        assertEquals(false, incomplete.complete)
        assertNull(incomplete.text)
        assertEquals(listOf(SmsMessage.Peer("010", null)), incomplete.peers)
        val complete = withParts!!.single()
        assertEquals(true, complete.complete)
        assertEquals("본문", complete.text)
    }
}
