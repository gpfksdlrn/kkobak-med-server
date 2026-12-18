package com.kkobak.server.application.medication;

import com.kkobak.server.domain.medication.MealTiming;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 약 등록/수정에 필요한 값 묶음 (약의 정체만). 복용 기간과 시간은 RegimenCommand 가 받는다.
// HTTP(presentation)와 상관없는 application 계층의 입력 모양이다.
@Getter
@RequiredArgsConstructor
public class MedicationCommand {

    private final String name;
    private final String dosageText;
    private final MealTiming mealTiming;
}
