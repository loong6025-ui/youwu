package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 宝贝（二手商品）。
 *
 * 二手是【一物一价】：没有 SPU/SKU 概念，一件商品就是一条记录，
 * 卖掉了就没了。这跟电商的库存模型完全不同。
 */
@Data
@TableName(value = "item", autoResultMap = true)
public class Item {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sellerId;

    private String title;

    private String description;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    private String category;

    /** 售价。一律 BigDecimal */
    private BigDecimal price;

    /** 原价，仅用于展示折扣 */
    private BigDecimal originalPrice;

    /** 成色 1-10。注意字段名不是 condition —— 那是 MySQL 保留字 */
    private Integer conditionLv;

    /** 是否可小刀 */
    private Integer negotiable;

    /** 卖家可接受的最低价。借鉴闲鱼"小刀"：把无限议价收敛成有限博弈 */
    private BigDecimal minPrice;

    /** 0 面交 1 邮寄 2 都可 */
    private Integer delivery;

    /** 0 在售 1 已锁定 2 已售出 3 下架 */
    private Integer status;

    /** 乐观锁。一物只能被一个人买走，并发下单靠它防超卖 */
    private Integer version;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    // ---- 状态常量 ----

    public static final int STATUS_ON_SALE = 0;
    public static final int STATUS_LOCKED = 1;
    public static final int STATUS_SOLD = 2;
    public static final int STATUS_OFF_SHELF = 3;
}
