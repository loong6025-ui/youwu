package com.example.youwu.service;

import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.entity.User;
import com.example.youwu.mapper.UserMapper;
import com.example.youwu.security.UserContext;
import com.example.youwu.vo.InteractionVO;
import com.example.youwu.vo.PostVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SocialInteractionTest {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PostService postService;

    @Autowired
    private PostInteractionService postInteractionService;

    @Autowired
    private FollowService followService;

    private Long authorId;
    private Long readerId;
    private Long postId;

    @BeforeEach
    void setUp() {
        authorId = createUser("author");
        readerId = createUser("reader");
        CreatePostRequest request = new CreatePostRequest();
        request.setTitle("社交互动测试帖");
        request.setContent("用于验证点赞/收藏/关注");
        postId = postService.createPost(authorId, request);
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("点赞/收藏可切换，关注后进入关注流，取关后消失")
    void 点赞收藏关注() {
        UserContext.set(readerId);

        InteractionVO liked = postInteractionService.toggleLike(readerId, postId);
        assertThat(liked.liked()).isTrue();
        assertThat(liked.likeCount()).isEqualTo(1);

        InteractionVO unliked = postInteractionService.toggleLike(readerId, postId);
        assertThat(unliked.liked()).isFalse();
        assertThat(unliked.likeCount()).isZero();

        InteractionVO collected = postInteractionService.toggleCollect(readerId, postId);
        assertThat(collected.collected()).isTrue();
        assertThat(collected.collectCount()).isEqualTo(1);

        assertThat(followService.toggle(readerId, authorId)).isTrue();

        List<PostVO> following = postService.feedFollowing(readerId, 0, 10);
        assertThat(following).anyMatch(post ->
                post.getId().equals(postId) && post.isCollected() && post.isFollowed());

        assertThat(followService.toggle(readerId, authorId)).isFalse();
        assertThat(postService.feedFollowing(readerId, 0, 10)).isEmpty();
    }

    private Long createUser(String prefix) {
        User user = new User();
        user.setUsername(prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        user.setPassword("$2a$10$placeholder-hash-not-used-in-tests");
        user.setNickname(prefix);
        user.setCreditScore(100);
        user.setStatus(0);
        userMapper.insert(user);
        return user.getId();
    }
}
