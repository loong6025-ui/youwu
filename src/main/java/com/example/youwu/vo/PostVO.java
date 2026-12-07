package com.example.youwu.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子对外视图（信息流卡片与详情共用）。
 *
 * 设计成扁平结构而不是嵌套 author/item 对象，是为了让信息流的 JOIN 查询
 * 一次取全、避免 N+1。代价是字段稍多，但换来的是单条 SQL。
 */
@Data
public class PostVO {

    private Long id;

    // ---- 内容 ----
    private String title;
    private String content;
    private List<String> images;
    private List<String> tags;

    // ---- 作者 ----
    private Long userId;
    private String authorNickname;
    private String authorAvatar;

    // ---- 关联宝贝（itemId 为空表示纯分享帖）----
    private Long itemId;
    private BigDecimal price;
    private BigDecimal originalPrice;
    private Integer conditionLv;
    private Integer negotiable;
    private Integer itemStatus;

    /** 是否有宝贝。前端据此决定渲染"价格胶囊 + 想要按钮"还是纯内容卡片 */
    public boolean isForSale() {
        return itemId != null;
    }

    // ---- 统计 ----
    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;

    /** 当前登录用户是否已点赞/收藏/关注作者；未登录时均为 false */
    private boolean liked;
    private boolean collected;
    private boolean followed;

    private LocalDateTime createTime;
}
