package com.black.feature.usagelog.ui

import com.black.core.util.InstalledAppResolver
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.StoredUsageLogRecord
import javax.inject.Inject

/**
 * 저장된 기록을 화면용 항목으로 변환
 *
 * 최근 기록 탭 등 다른 화면도 같은 변환을 쓰도록 공개함.
 */
class UsageLogRecordItemMapper @Inject constructor(
    private val installedAppResolver: InstalledAppResolver,
) {

    /**
     * 저장된 기록을 화면용 항목으로 변환
     *
     * 알림 제거 기록의 앱 이름은 같은 목록의 같은 key 알림 게시 기록에서 가져오고, 없을 때만 패키지별로 기억해 두는 조회([InstalledAppResolver.cachedLabel])를 씀.
     * 이 조회가 PackageManager를 불러 블로킹이라 IO 디스패처에서 호출해야 함.
     */
    fun map(records: List<StoredUsageLogRecord>): List<UsageLogRecordItem> {
        val postedAppNames = records.mapNotNull { it.record as? NotificationPostedRecord }
            .associate { it.key to it.appName }
        return records.map { stored ->
            val record = stored.record
            val appLabel = (record as? NotificationRemovedRecord)?.let { removed ->
                postedAppNames[removed.key]
                    ?: installedAppResolver.cachedLabel(removed.packageName)
            }
            UsageLogRecordItem(stored.id, record, appLabel)
        }
    }
}
