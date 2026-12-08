package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.PostService;
import com.example.youwu.vo.PostVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 信息流。公开访问 —— 未登录也能浏览，这是社区类产品的常态，
 * 也是冷启动期降低门槛的必要设计。
 */
@RestController
@RequestMapping("/api/feed")
@RequiredArgsConstructor
public class FeedController {

    private final PostService postService;

    /**
     * 发现流。
     *
     * 分页用 offset。局限：深翻页时若前面有帖子被删或新增，后续页会错位
     * （业界称"内容漂移"）。作品集规模下可接受，M2 引入游标分页时替换。
     */
    @GetMapping
    public Result<List<PostVO>> discover(@RequestParam(defaultValue = "0") int offset,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String keyword) {
        return Result.success(postService.feed(offset, size, keyword));
    }

    /** 关注流：只看当前用户关注的人的帖子 */
    @GetMapping("/following")
    public Result<List<PostVO>> following(@RequestParam(defaultValue = "0") int offset,
                                          @RequestParam(defaultValue = "20") int size) {
        return Result.success(
                postService.feedFollowing(UserContext.require(), offset, size));
    }
}
