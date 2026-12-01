package com.black.feature.usagelog.data.usecase

/**
 * 같은 key의 알림이 다시 게시될 때 이미 기록한 내용을 걸러냄
 *
 * 알림 모양마다 거르는 단위가 다름.
 * - 메시지 스타일: 메시지(시각·문구)마다 기록 여부를 기억해 아직 기록하지 않은 메시지만 돌려줌([newMessages]).
 * 갱신 빈도 제한으로 중간 게시가 버려지거나 밀린 메시지를 한 번에 게시해도 빠지지 않고, 같은 메시지를 두 번 기록하지 않음.
 * - InboxStyle: 줄마다 기록 여부를 기억해 새 줄만 돌려줌([newLines]).
 * - 그 밖의 알림: 제목·본문·알림 시각(`Notification.when`)이 직전과 같으면 중복([isDuplicate]).
 * 진행률 갱신처럼 내용이 그대로인 재게시는 거르고, 고정 알림 id로 같은 문구를 새로 게시하면(같은 금액 재결제 등) 시각이 달라 거르지 않음.
 *
 * 최근 [maxEntries]개 key만 기억하고 넘치면 가장 오래 전에 넣은 key부터 잊음.
 * [NotificationRecorder]의 단일 소비 코루틴이 차례로 불러 동기화하지 않음.
 *
 * @param startedAt 기록기가 시작한 시각. 기억이 없는 key의 메시지 중 이 시각 전 것은 이전 기록기가 이미 기록했을 수 있어 마지막 메시지만 기록함
 */
class NotificationDuplicateFilter(private val startedAt: Long, private val maxEntries: Int = 500) {

    private val memories = object : LinkedHashMap<String, Memory>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Memory>) = size > maxEntries
    }

    private fun memoryOf(key: String): Memory = memories.getOrPut(key) { Memory() }

    /**
     * 직전에 같은 key로 같은 내용이 들어왔으면 true, 아니면 내용을 기억하고 false
     *
     * [postedWhen]은 알림의 `when`.
     */
    fun isDuplicate(key: String, title: String?, text: String?, postedWhen: Long): Boolean {
        val memory = memoryOf(key)
        val content = Content(title, text, postedWhen)
        if (memory.content == content) {
            return true
        }
        memory.content = content
        return false
    }

    /**
     * [messages] 중 아직 기록하지 않은 메시지를 돌려주고 기록한 것으로 기억
     *
     * 이 key의 메시지를 처음 보면(기록기 재시작 직후 등) [startedAt] 이후 메시지만 돌려주고, 없으면 마지막 메시지 하나를 돌려줌.
     * 그 앞 메시지는 이전 기록기가 기록했을 수 있어, 다시 게시된 대화 이력이 통째로 다시 기록되지 않게 함.
     */
    fun newMessages(key: String, messages: List<NotificationMessage>): List<NotificationMessage> {
        val memory = memoryOf(key)
        val fresh = if (memory.messages.isEmpty()) {
            messages.filter { it.time >= startedAt }.ifEmpty { listOfNotNull(messages.lastOrNull()) }
        } else {
            messages.filter { it !in memory.messages }
        }
        memory.messages.addAll(messages)
        trim(memory.messages)
        return fresh
    }

    /** [lines] 중 아직 기록하지 않은 줄을 돌려주고 기록한 것으로 기억 */
    fun newLines(key: String, lines: List<String>): List<String> {
        val memory = memoryOf(key)
        val fresh = lines.filter { it !in memory.lines }.distinct()
        memory.lines.addAll(lines)
        trim(memory.lines)
        return fresh
    }

    /**
     * 알림이 제거되면 그 key의 내용·줄 기억을 지움
     *
     * 시각이 없는 내용·줄은 지워야 같은 내용의 새 게시를 놓치지 않음.
     * 메시지는 시각으로 구분돼 같은 문구의 새 메시지를 거르지 않으므로, 제거 뒤 다시 게시된 대화 이력이 또 기록되지 않도록 남겨 둠.
     */
    fun forgetContent(key: String) {
        val memory = memories[key] ?: return
        memory.content = null
        memory.lines.clear()
    }

    /**
     * 기록을 저장하지 못한 게시의 기억을 지움
     *
     * 내용·줄 기억과 [messages]를 지워 같은 내용이 다시 게시되면 기록함.
     */
    fun forgetUnsaved(key: String, messages: List<NotificationMessage>) {
        forgetContent(key)
        memories[key]?.messages?.removeAll(messages.toSet())
    }

    /** 오래 전에 넣은 항목부터 지워 key 하나의 기억을 [MAX_ITEMS_PER_KEY]개로 제한 */
    private fun <T> trim(items: LinkedHashSet<T>) {
        val iterator = items.iterator()
        while (items.size > MAX_ITEMS_PER_KEY && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }

    private class Memory {
        var content: Content? = null
        val messages = LinkedHashSet<NotificationMessage>()
        val lines = LinkedHashSet<String>()
    }

    private data class Content(val title: String?, val text: String?, val postedWhen: Long)

    private companion object {
        /**
         * key 하나에 기억하는 메시지·줄 수 상한
         *
         * 메시지 앱이 한 알림에 담는 최근 메시지 수보다 넉넉히 잡아, 알림에 남아 있는 메시지를 잊고 다시 기록하지 않게 함.
         */
        const val MAX_ITEMS_PER_KEY = 200
    }
}
