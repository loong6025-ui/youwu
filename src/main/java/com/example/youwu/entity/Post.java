package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子。
 *
 * ★ 本产品的核心抽象：{@link #itemId} 可空。
 *   为空  → 一条纯粹的分享
 *   不为空 → 这条内容挂着一件在卖的宝贝
 *
 * 发布时只有一个编辑器、顶部一个开关，两者在同一条信息流里混排。
 * 这样避开了"交易区 + 社区区"双引擎会带来的两套治理成本
 * （闲鱼的鱼塘正是因此被关停的）。
 */
@Data
@TableName(value = "post", autoResultMap = true)
public class Post {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    private String content;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> tags;

    /** ★ 关联的宝贝 ID。为空即纯分享帖 —— 整个产品最关键的字段 */
    private Long itemId;

    /** 0 草稿 1 已发布 2 已删除 3 审核不通过 */
    private Integer status;

    private Integer viewCount;

    private Integer likeCount;

    private Integer collectCount;

    private Integer commentCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    // ---- 状态常量 ----

    public static final int STATUS_DRAFT = 0;
    public static final int STATUS_PUBLISHED = 1;
    public static final int STATUS_DELETED = 2;
    public static final int STATUS_REJECTED = 3;
}
