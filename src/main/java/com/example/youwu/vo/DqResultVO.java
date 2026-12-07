package com.example.youwu.vo;

import com.example.youwu.entity.DqResult;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record DqResultVO(
        Long id,
        String ruleCode,
        LocalDate checkDate,
        String status,
        String actualValue,
        String expectedValue,
        String detail,
        LocalDateTime checkedAt
) {

    public static DqResultVO from(DqResult result) {
        return new DqResultVO(
                result.getId(),
                result.getRuleCode(),
                result.getCheckDate(),
                result.getStatus(),
                result.getActualValue(),
                result.getExpectedValue(),
                result.getDetail(),
                result.getCheckedAt()
        );
    }
}
