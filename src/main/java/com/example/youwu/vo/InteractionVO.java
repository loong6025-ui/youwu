package com.example.youwu.vo;

/**
 * 点赞/收藏切换结果。
 */
public record InteractionVO(
        boolean liked,
        boolean collected,
        int likeCount,
        int collectCount
) {
}
