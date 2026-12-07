package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.youwu.common.ContentGuard;
import com.example.youwu.entity.Comment;
import com.example.youwu.entity.Post;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.CommentMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.vo.CommentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 评论：独立表存储，评论数用 post.comment_count 做展示冗余。
 * 删除是逻辑删除，保留审计记录。
 */
@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentMapper commentMapper;
    private final PostMapper postMapper;
    private final ContentGuard contentGuard;

    @Transactional
    public Long add(Long userId, Long postId, String content) {
        contentGuard.assertClean(content);
        Post post = postMapper.selectById(postId);
        if (post == null || post.getStatus() == null || post.getStatus() != Post.STATUS_PUBLISHED) {
            throw BizException.notFound("帖子不存在或已删除");
        }
        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setUserId(userId);
        comment.setContent(content.trim());
        comment.setStatus(Comment.STATUS_NORMAL);
        commentMapper.insert(comment);
        postMapper.incrementCommentCount(postId, 1);
        return comment.getId();
    }

    public List<CommentVO> list(Long postId, int offset, int size) {
        return commentMapper.selectByPostId(postId, Math.max(offset, 0), clampSize(size));
    }

    @Transactional
    public void delete(Long commentId, Long userId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null || comment.getStatus() == null
                || comment.getStatus() != Comment.STATUS_NORMAL
                || !comment.getUserId().equals(userId)) {
            throw BizException.notFound("评论不存在或无权删除");
        }
        int affected = commentMapper.update(null, new LambdaUpdateWrapper<Comment>()
                .eq(Comment::getId, commentId)
                .eq(Comment::getUserId, userId)
                .eq(Comment::getStatus, Comment.STATUS_NORMAL)
                .set(Comment::getStatus, Comment.STATUS_DELETED));
        if (affected == 0) {
            throw BizException.notFound("评论不存在或无权删除");
        }
        postMapper.incrementCommentCount(comment.getPostId(), -1);
    }

    private int clampSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, 50);
    }
}
