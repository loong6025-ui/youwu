package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dq_rule")
public class DqRule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String target;

    /** freshness / volume / duplicate / reconcile */
    private String ruleType;

    /** JSON 字符串 */
    private String config;

    private Integer status;

    private LocalDateTime createTime;
}
