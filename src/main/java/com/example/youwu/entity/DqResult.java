package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("dq_result")
public class DqResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String ruleCode;

    private LocalDate checkDate;

    /** PASS / WARN / FAIL */
    private String status;

    private String actualValue;

    private String expectedValue;

    private String detail;

    private LocalDateTime checkedAt;
}
