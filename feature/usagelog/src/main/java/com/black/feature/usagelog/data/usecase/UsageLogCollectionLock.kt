package com.black.feature.usagelog.data.usecase

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 기기 사용 기록 수집 잠금
 *
 * 앱 사용 수집([UsageStatsCollector]), 문자 수집([SmsCollector]), 수집 켜기·끄기와 주기 수집 작업 예약·취소([UsageLogCollectionController])가 함께 씀.
 * 커서·열린 구간·문자 진행 상태를 바꾸는 쪽(켜기·끄기)이 진행 중인 수집의 저장에 덮이지 않고, 켜짐 상태와 예약 순서가 맞음.
 * 예약 복구가 잠금 밖에서 예약하면 켜짐을 확인한 뒤 끼어든 끄기가 취소한 작업을 다시 예약함.
 * 수집기 인스턴스가 작업·화면마다 따로 만들어져 잠금은 프로세스에 하나.
 *
 * 잠금은 재진입되지 않아 잠금 안에서 잠금을 다시 잡는 함수를 부르면 교착됨.
 * 그래서 잠금 안에서 부를 함수는 [withLock]만 만들 수 있는 [Held]를 매개변수로 받고, 잠금을 잡는 함수는 받지 않아 둘을 바꿔 넣으면 컴파일되지 않음.
 */
object UsageLogCollectionLock {

    private val mutex = Mutex()

    /** 잠금을 잡고 [block] 실행 */
    suspend fun <T> withLock(block: suspend (Held) -> T): T = mutex.withLock { block(HeldLock) }

    /** [withLock] 안에서만 받는 잠금 보유 표시 */
    sealed interface Held

    private data object HeldLock : Held
}
