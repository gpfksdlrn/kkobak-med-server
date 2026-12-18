package com.kkobak.server.domain.medication;

/**
 * 약의 복용 상태. 저장하지 않고 "그날 복용 기간인 요법이 있는가" 로 계산한다.
 * 어느 날을 기준으로 하느냐에 따라 달라지므로, '오늘'은 클라이언트가 보낸 날짜를 쓴다.
 */
public enum MedicationStatus {

    /** 그 날짜에 복용 기간인 요법이 있다 */
    ONGOING,

    /** 요법은 있는데 그 날짜에 복용 기간인 것이 없다. 목록에서 사라지지는 않는다 */
    FINISHED,

    /** 요법이 아직 하나도 없다. 약만 등록하고 복용 기간을 안 정한 상태 */
    NO_REGIMEN
}
