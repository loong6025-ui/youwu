package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.CreateCommentRequest;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.CommentService;
import com.example.youwu.vo.CommentVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @PostMapping("/api/posts/{postId}/comments")
    public Result<Long> add(@PathVariable Long postId,
                            @Valid @RequestBody CreateCommentRequest request) {
        return Result.success(
                commentService.add(UserContext.require(), postId, request.getContent()));
    }

    @GetMapping("/api/posts/{postId}/comments")
    public Result<List<CommentVO>> list(@PathVariable Long postId,
                                        @RequestParam(defaultValue = "0") int offset,
                                        @RequestParam(defaultValue = "20") int size) {
        return Result.success(commentService.list(postId, offset, size));
    }

    @DeleteMapping("/api/comments/{commentId}")
    public Result<Void> delete(@PathVariable Long commentId) {
        commentService.delete(commentId, UserContext.require());
        return Result.success();
    }
}
