package com.example.youwu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.youwu.entity.Post;
import com.example.youwu.vo.PostVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface PostMapper extends BaseMapper<Post> {

    /**
     * 发现流：按加权分数排序。
     *
     * 注意这是工业界「召回→粗排→精排→重排」四段式的【教学化裁剪】——
     * 单阶段打分，好处是可解释、可调参、可演示，不假装是推荐系统。
     * 真正的个性化由物灵的对话式检索承担。
     *
     * 分页用 offset。代价是深翻页时会有"内容漂移"（前面的帖子被删/新增导致
     * 后续页错位），在作品集规模下可接受；M2 引入游标分页时再改。
     */
    List<PostVO> selectFeed(@Param("offset") int offset,
                            @Param("size") int size,
                            @Param("keyword") String keyword);

    /** 某个用户的帖子（个人主页用） */
    List<PostVO> selectByUserId(@Param("userId") Long userId,
                                @Param("offset") int offset,
                                @Param("size") int size);

    /** 按 ID 查详情。带 user_id 条件时用于越权校验；为 null 时查公开帖子 */
    PostVO selectVoById(@Param("id") Long id);

    /**
     * Redis 计数批量落库。
     * 用增量而不是覆盖，避免并发下丢失其他实例/其他窗口的计数。
     */
    @Update("""
            UPDATE post
            SET view_count = view_count + #{viewDelta},
                like_count = like_count + #{likeDelta},
                collect_count = collect_count + #{collectDelta}
            WHERE id = #{postId}
            """)
    int incrementCounts(@Param("postId") Long postId,
                        @Param("viewDelta") long viewDelta,
                        @Param("likeDelta") long likeDelta,
                        @Param("collectDelta") long collectDelta);

    /** 点赞/收藏切换时直接改计数，GREATEST 防止并发下减成负数 */
    @Update("""
            UPDATE post
            SET like_count = GREATEST(0, like_count + #{likeDelta}),
                collect_count = GREATEST(0, collect_count + #{collectDelta})
            WHERE id = #{postId}
            """)
    int updateInteractionCounts(@Param("postId") Long postId,
                                @Param("likeDelta") int likeDelta,
                                @Param("collectDelta") int collectDelta);

    /** 关注流：只看当前用户关注的人的帖子 */
    List<PostVO> selectFollowingFeed(@Param("userId") Long userId,
                                     @Param("offset") int offset,
                                     @Param("size") int size);

    @Update("""
            UPDATE post
            SET comment_count = GREATEST(0, comment_count + #{delta})
            WHERE id = #{postId}
            """)
    int incrementCommentCount(@Param("postId") Long postId, @Param("delta") int delta);
}
