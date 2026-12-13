package com.black.app.ui.main.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.black.core.data.BaseDataStore
import com.black.core.data.blackDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 메인 화면 설정 저장소 */
class MainDataStore @Inject constructor(
    @ApplicationContext context: Context,
) : BaseDataStore(context) {
    companion object {
        private val Context.mainDataStore: DataStore<Preferences> by blackDataStore(name = "main")
        private val KEY_PINNED_TOOLS = stringPreferencesKey("MainPinnedTools")
        private const val SEPARATOR = ","
    }

    override fun getDataStore(context: Context): DataStore<Preferences> = context.mainDataStore

    /** 고정한 도구 이름 목록(저장한 적 없으면 null) */
    fun pinnedToolNames(): Flow<List<String>?> = flow(KEY_PINNED_TOOLS).map { saved -> saved?.let(::parseNames) }

    /**
     * 고정한 도구 이름 목록을 읽어 [transform]으로 바꿔 저장하는 일을 DataStore 갱신 한 번 안에서 처리
     *
     * 읽기와 저장 사이에 다른 고정, 해제가 끼어들지 않아 겹친 변경이 사라지지 않음.
     * [transform]은 저장한 적 없으면 null을 받고, null을 돌려주면 저장한 적 없는 상태로 둠.
     */
    suspend fun updatePinnedToolNames(transform: (List<String>?) -> List<String>?): Result<Unit> =
        updateNullableWith(KEY_PINNED_TOOLS) { saved ->
            transform(saved?.let(::parseNames))?.joinToString(SEPARATOR)
        }.map { }

    private fun parseNames(saved: String): List<String> = saved.split(SEPARATOR).filter { it.isNotBlank() }
}
