package com.black.feature.todo.ui

import androidx.annotation.StringRes
import com.black.feature.todo.R
import com.black.feature.todo.model.TodoSyncStatus

/**
 * 동기화 결과에 대응하는 문구 리소스
 *
 * 성공과 미설정은 문구 없이 null.
 */
@StringRes
fun todoSyncFailureMessageResId(status: TodoSyncStatus): Int? = when (status) {
    TodoSyncStatus.SUCCESS, TodoSyncStatus.NOT_CONFIGURED -> null
    TodoSyncStatus.AUTH_ERROR -> R.string.todo_sync_auth_error
    TodoSyncStatus.NETWORK_ERROR -> R.string.todo_sync_network_error
    TodoSyncStatus.SERVER_ERROR -> R.string.todo_sync_server_error
    TodoSyncStatus.REQUEST_ERROR -> R.string.todo_sync_request_error
    TodoSyncStatus.STORAGE_ERROR -> R.string.todo_sync_storage_error
}
