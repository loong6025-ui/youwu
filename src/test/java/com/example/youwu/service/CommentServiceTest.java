package com.example.youwu.service;

import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.entity.Post;
import com.example.youwu.entity.User;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.mapper.UserMapper;
import com.example.youwu.vo.CommentVO;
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
class CommentServiceTest {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PostService postService;

    @Autowired
    private CommentService commentService;

    @Autowired
    private PostMapper postMapper;

    private Long authorId;
    private Long readerId;
    private Long postId;

    @BeforeEach
    void setUp() {
        authorId = createUser("author");
        readerId = createUser("reader");
        CreatePostRequest request = new CreatePostRequest();
        request.setTitle("评论测试帖");
        request.setContent("用于验证评论");
        postId = postService.createPost(authorId, request);
    }

    @Test
    @DisplayName("评论新增/列表/删除与 comment_count 同步")
    void 评论生命周期() {
        Long commentId = commentService.add(readerId, postId, "写得不错");

        List<CommentVO> comments = commentService.list(postId, 0, 10);
        assertThat(comments).hasSize(1);
        assertThat(comments.get(0).getContent()).isEqualTo("写得不错");
        assertThat(postMapper.selectById(postId).getCommentCount()).isEqualTo(1);

        commentService.delete(commentId, readerId);

        assertThat(commentService.list(postId, 0, 10)).isEmpty();
        assertThat(postMapper.selectById(postId).getCommentCount()).isZero();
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
