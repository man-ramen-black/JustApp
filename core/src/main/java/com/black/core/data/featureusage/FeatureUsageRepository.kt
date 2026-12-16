package com.black.core.data.featureusage

import android.content.Context
import com.black.core.di.HiltModule
import com.black.core.util.JsonUtil
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** 기능 사용 기록 종류 */
enum class FeatureUsageKind {
    /** 화면 진입 */
    SCREEN,

    /** 화면 안 동작(도구 열기, 켜고 끄기 등) */
    ACTION,
}

/**
 * 내보내기 파일 한 줄
 *
 * 분석 쪽이 읽는 형식이라 필드 이름을 바꾸면 기존에 내보낸 파일과 형식이 달라짐.
 */
@Serializable
data class FeatureUsageExportLine(
    val time: Long,
    val kind: String,
    val name: String,
    val target: String?,
    val detail: String?,
)

/**
 * 앱 안 화면 진입, 기능 사용 기록 저장소
 *
 * 화면 개선 근거를 모으는 기록이라 저장 실패가 앱 동작을 막지 않도록 [record]는 저장을 기다리지 않고 실패는 로그만 남김.
 * 앱 DB는 실사용(stable) 빌드에서 adb로 읽을 수 없어 [exportJsonLines]가 앱 전용 외부 저장소에 JSON Lines 파일로 내보냄
 * (`adb pull /sdcard/Android/data/<applicationId>/files/feature-usage/feature-usage.jsonl`).
 * 주 생성자는 테스트용이고 운영 코드는 [Inject] 보조 생성자를 씀.
 *
 * @param scope [record]의 저장을 띄울 앱 수명 범위
 * @param exportDirectory 내보내기 파일을 둘 폴더
 * @param ioDispatcher 내보내기 파일 쓰기를 실행할 디스패처
 * @param clock 기록 시각
 */
@Singleton
class FeatureUsageRepository(
    private val dao: FeatureUsageDao,
    private val scope: CoroutineScope,
    private val exportDirectory: () -> File,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @Named(HiltModule.NAME_MAIN_SCOPE) scope: CoroutineScope,
    ) : this(
        FeatureUsageDatabase.getInstance(context).dao(),
        scope,
        // 외부 저장소를 쓸 수 없는 상태면 null이라 앱 내부 폴더로 대신함(이때는 adb로 읽을 수 없음)
        { File(context.getExternalFilesDir(null) ?: context.filesDir, EXPORT_DIRECTORY_NAME) },
        Dispatchers.IO,
        System::currentTimeMillis,
    )

    /**
     * 기록 한 건 저장
     *
     * 시각은 호출 순간에 정해 저장이 늦어져도 순서가 어긋나지 않음.
     */
    fun record(kind: FeatureUsageKind, name: String, target: String? = null, detail: String? = null) {
        val entity = FeatureUsageEntity(time = clock(), kind = kind.name, name = name, target = target, detail = detail)
        scope.launch {
            runSuspendCatching { dao.insert(entity) }.onFailure { failure ->
                Log.w("[FeatureUsageRepository] 기록 저장 실패: ${failure::class.java.simpleName}")
            }
        }
    }

    /** [since] 이후 [kind] 기록을 이름, 대상별로 센 결과(횟수 내림차순, 같으면 최근 기록 순) */
    suspend fun counts(kind: FeatureUsageKind, since: Long): List<FeatureUsageCount> = dao.counts(kind.name, since)

    /**
     * 전체 기록을 시각 순 JSON Lines 파일로 내보내고 그 파일을 돌려줌
     *
     * 쓰는 도중 실패해도 직전에 내보낸 파일이 깨지지 않도록 임시 파일에 다 쓴 뒤 바꿔 넣음.
     */
    suspend fun exportJsonLines(): File {
        val entities = dao.getAll()
        return withContext(ioDispatcher) {
            val directory = exportDirectory().apply { mkdirs() }
            val file = File(directory, EXPORT_FILE_NAME)
            val temporaryFile = File(directory, "$EXPORT_FILE_NAME.tmp")
            temporaryFile.bufferedWriter().use { writer ->
                entities.forEach { entity ->
                    val line = FeatureUsageExportLine(entity.time, entity.kind, entity.name, entity.target, entity.detail)
                    writer.appendLine(checkNotNull(JsonUtil.to(line, true, JsonUtil.kotlinSerializationCompact)))
                }
            }
            check(temporaryFile.renameTo(file)) { "내보내기 파일 교체 실패" }
            file
        }
    }

    companion object {
        const val EXPORT_DIRECTORY_NAME = "feature-usage"
        const val EXPORT_FILE_NAME = "feature-usage.jsonl"
    }
}
