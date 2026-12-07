package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.dto.ItemSpec;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.PostInteractionService;
import com.example.youwu.service.PostService;
import com.example.youwu.vo.InteractionVO;
import com.example.youwu.vo.PostVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 帖子接口。
 *
 * ★ 发布是一个接口而不是两个：
 *   CreatePostRequest 里的 item 字段有值即在卖，无值即纯分享。
 *   前端只对应一个编辑器 + 顶部一个开关。
 */
@RestController
@RequestMapping("/api/posts")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;
    private final PostInteractionService postInteractionService;

    /** 发布。item 字段可空 —— 这就是整个产品的核心分叉 */
    @PostMapping
    public Result<Long> create(@Valid @RequestBody CreatePostRequest request) {
        return Result.success(postService.createPost(UserContext.require(), request));
    }

    /** 帖子详情。公开访问 */
    @GetMapping("/{postId}")
    public Result<PostVO> detail(@PathVariable Long postId) {
        return Result.success(postService.getDetail(postId));
    }

    /**
     * 给已发布的纯分享帖补挂一件宝贝。
     * 支撑"今天晒图、明天想卖"的场景，不需要重新发帖。
     */
    @PostMapping("/{postId}/item")
    public Result<Long> attachItem(@PathVariable Long postId,
                                   @Valid @RequestBody ItemSpec spec) {
        return Result.success(postService.attachItem(postId, UserContext.require(), spec));
    }

    @DeleteMapping("/{postId}")
    public Result<Void> delete(@PathVariable Long postId) {
        postService.deletePost(postId, UserContext.require());
        return Result.success();
    }

    /** 点赞切换：返回最新点赞/收藏状态与计数 */
    @PostMapping("/{postId}/like")
    public Result<InteractionVO> like(@PathVariable Long postId) {
        return Result.success(
                postInteractionService.toggleLike(UserContext.require(), postId));
    }

    /** 收藏切换 */
    @PostMapping("/{postId}/collect")
    public Result<InteractionVO> collect(@PathVariable Long postId) {
        return Result.success(
                postInteractionService.toggleCollect(UserContext.require(), postId));
    }

    /** 某个用户的公开帖子。个人主页用，公开访问 */
    @GetMapping("/user/{userId}")
    public Result<List<PostVO>> byUser(@PathVariable Long userId,
                                       @RequestParam(defaultValue = "0") int offset,
                                       @RequestParam(defaultValue = "20") int size) {
        return Result.success(postService.listByUser(userId, offset, size));
    }
}
