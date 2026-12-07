package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 指标字典。
 *
 * 一个指标一个 code、一个口径、一个 SQL 模板、一个 owner、一个版本。
 * 禁止在 Controller/前端硬编码同名指标。
 */
@Data
@TableName("metric_def")
public class MetricDef {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String description;

    /** 业务口径，人话 */
    private String definition;

    /** 预定义 SQL 模板，只允许 :start / :end 参数 */
    private String sqlTemplate;

    private String grain;

    /** JSON 数组字符串，如 ["dt"] */
    private String dimensions;

    private String unit;

    private String owner;

    private Integer version;

    /** 1 启用 0 停用 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
