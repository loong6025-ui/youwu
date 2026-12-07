package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.entity.Follow;
import com.example.youwu.entity.Post;
import com.example.youwu.entity.PostCollect;
import com.example.youwu.entity.PostLike;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.FollowMapper;
import com.example.youwu.mapper.PostCollectMapper;
import com.example.youwu.mapper.PostLikeMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.security.UserContext;
import com.example.youwu.vo.InteractionVO;
import com.example.youwu.vo.PostVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 帖子互动：点赞/收藏切换 + 列表状态填充。
 *
 * 用户状态用唯一索引保证幂等；展示计数直接更新 post 表。
 * 浏览数才走 Redis 计数（高频），点赞/收藏是低频动作，直接落库更简单可靠。
 */
@Service
@RequiredArgsConstructor
public class PostInteractionService {

    private final PostMapper postMapper;
    private final PostLikeMapper postLikeMapper;
    private final PostCollectMapper postCollectMapper;
    private final FollowMapper followMapper;

    public void enrich(List<PostVO> posts) {
        if (posts == null || posts.isEmpty()) {
            return;
        }
        Long userId = UserContext.get();
        if (userId == null) {
            posts.forEach(post -> {
                post.setLiked(false);
                post.setCollected(false);
                post.setFollowed(false);
            });
            return;
        }

        List<Long> postIds = posts.stream().map(PostVO::getId).toList();
        Set<Long> likedPostIds = postLikeMapper.selectList(new LambdaQueryWrapper<PostLike>()
                        .eq(PostLike::getUserId, userId)
                        .in(PostLike::getPostId, postIds))
                .stream().map(PostLike::getPostId).collect(Collectors.toSet());
        Set<Long> collectedPostIds = postCollectMapper.selectList(new LambdaQueryWrapper<PostCollect>()
                        .eq(PostCollect::getUserId, userId)
                        .in(PostCollect::getPostId, postIds))
                .stream().map(PostCollect::getPostId).collect(Collectors.toSet());

        List<Long> authorIds = posts.stream().map(PostVO::getUserId).distinct().toList();
        Set<Long> followedUserIds = followMapper.selectList(new LambdaQueryWrapper<Follow>()
                        .eq(Follow::getFollowerId, userId)
                        .in(Follow::getFolloweeId, authorIds))
                .stream().map(Follow::getFolloweeId).collect(Collectors.toSet());

        for (PostVO post : posts) {
            post.setLiked(likedPostIds.contains(post.getId()));
            post.setCollected(collectedPostIds.contains(post.getId()));
            post.setFollowed(followedUserIds.contains(post.getUserId()));
        }
    }

    @Transactional
    public InteractionVO toggleLike(Long userId, Long postId) {
        requirePublished(postId);
        PostLike existing = postLikeMapper.selectOne(new LambdaQueryWrapper<PostLike>()
                .eq(PostLike::getUserId, userId)
                .eq(PostLike::getPostId, postId));

        boolean liked;
        if (existing == null) {
            PostLike like = new PostLike();
            like.setUserId(userId);
            like.setPostId(postId);
            try {
                postLikeMapper.insert(like);
                postMapper.updateInteractionCounts(postId, 1, 0);
            } catch (DuplicateKeyException ignored) {
                // 并发重复点赞：唯一索引已经保证只有一条，计数不再加
            }
            liked = true;
        } else {
            postLikeMapper.deleteById(existing.getId());
            postMapper.updateInteractionCounts(postId, -1, 0);
            liked = false;
        }
        return result(userId, postId, liked);
    }

    @Transactional
    public InteractionVO toggleCollect(Long userId, Long postId) {
        requirePublished(postId);
        PostCollect existing = postCollectMapper.selectOne(new LambdaQueryWrapper<PostCollect>()
                .eq(PostCollect::getUserId, userId)
                .eq(PostCollect::getPostId, postId));

        boolean collected;
        if (existing == null) {
            PostCollect collect = new PostCollect();
            collect.setUserId(userId);
            collect.setPostId(postId);
            try {
                postCollectMapper.insert(collect);
                postMapper.updateInteractionCounts(postId, 0, 1);
            } catch (DuplicateKeyException ignored) {
                // 并发重复收藏
            }
            collected = true;
        } else {
            postCollectMapper.deleteById(existing.getId());
            postMapper.updateInteractionCounts(postId, 0, -1);
            collected = false;
        }
        return result(userId, postId, collected);
    }

    private InteractionVO result(Long userId, Long postId, boolean likedOrCollected) {
        Post post = postMapper.selectById(postId);
        boolean liked = postLikeMapper.selectCount(new LambdaQueryWrapper<PostLike>()
                .eq(PostLike::getUserId, userId)
                .eq(PostLike::getPostId, postId)) > 0;
        boolean collected = postCollectMapper.selectCount(new LambdaQueryWrapper<PostCollect>()
                .eq(PostCollect::getUserId, userId)
                .eq(PostCollect::getPostId, postId)) > 0;
        return new InteractionVO(
                liked,
                collected,
                post == null || post.getLikeCount() == null ? 0 : post.getLikeCount(),
                post == null || post.getCollectCount() == null ? 0 : post.getCollectCount()
        );
    }

    private void requirePublished(Long postId) {
        Post post = postMapper.selectById(postId);
        if (post == null || post.getStatus() == null || post.getStatus() != Post.STATUS_PUBLISHED) {
            throw BizException.notFound("帖子不存在或已删除");
        }
    }
}
