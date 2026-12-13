package com.black.app.ui.main.data

import com.black.app.ui.main.tool.ToolKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** [MainRepository.pin] 결과 */
enum class PinResult {
    /** 고정됨(이미 고정돼 있던 경우 포함) */
    PINNED,

    /** 이미 [MainRepository.MAX_PINNED]개라 저장하지 않음 */
    LIMIT_REACHED,

    /** 저장 실패 */
    SAVE_FAILED,
}

/** 메인 고정 도구 목록 */
class MainRepository @Inject constructor(private val dataStore: MainDataStore) {
    companion object {
        const val MAX_PINNED = 4
        val DEFAULT_PINNED = listOf(ToolKey.SLEEP_ROUTINE, ToolKey.USAGE_TIMER, ToolKey.TV_REMOTE)
    }

    /** 저장한 적 없으면 [DEFAULT_PINNED], 알 수 없는 이름은 버림 */
    val pinnedTools: Flow<List<ToolKey>> = dataStore.pinnedToolNames().map(::toToolKeys)

    /**
     * 도구 고정
     *
     * 이미 [MAX_PINNED]개면 저장하지 않고 [PinResult.LIMIT_REACHED].
     * 개수 확인과 저장을 DataStore 갱신 한 번 안에서 해 동시에 고정해도 [MAX_PINNED]개를 넘지 않음.
     */
    suspend fun pin(tool: ToolKey): PinResult {
        var result = PinResult.PINNED
        val saved = dataStore.updatePinnedToolNames { names ->
            val current = toToolKeys(names)
            when {
                tool in current -> {
                    result = PinResult.PINNED
                    names
                }
                current.size >= MAX_PINNED -> {
                    result = PinResult.LIMIT_REACHED
                    names
                }
                else -> {
                    result = PinResult.PINNED
                    (current + tool).map { it.name }
                }
            }
        }
        return if (saved.isSuccess) result else PinResult.SAVE_FAILED
    }

    /**
     * 도구 고정 해제
     *
     * 저장에 실패하면 false.
     */
    suspend fun unpin(tool: ToolKey): Boolean =
        dataStore.updatePinnedToolNames { names ->
            val current = toToolKeys(names)
            if (tool in current) (current - tool).map { it.name } else names
        }.isSuccess

    private fun toToolKeys(names: List<String>?): List<ToolKey> =
        names?.mapNotNull { name -> ToolKey.entries.firstOrNull { it.name == name } } ?: DEFAULT_PINNED
}
