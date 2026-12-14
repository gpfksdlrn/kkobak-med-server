package com.kkobak.server.domain.medication;

/** 복용 방식. 정해진 시간에 먹는 약과, 필요할 때만 먹는 약(진통제 등)을 가른다. */
public enum DosingType {

    /** 정해진 시간에 먹는다. 복용 시간(Schedule)이 하나 이상 있고, 예정/완료/놓침이 있다. */
    SCHEDULED,

    /** 필요할 때만 먹는다(PRN). 복용 시간이 없고, 놓침이라는 개념이 없다. */
    AS_NEEDED
}
