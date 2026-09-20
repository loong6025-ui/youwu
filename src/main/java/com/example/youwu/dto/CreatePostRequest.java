package com.example.youwu.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发布请求 —— 一个编辑器承载两种内容。
 *
 * ★ item 字段可空是整个产品的核心设计：
 *   为空 → 纯分享帖
 *   不为空 → 挂了宝贝的帖子，信息流里会渲染价格胶囊和「想要」按钮
 *
 * 为什么不做成两个接口（/api/posts 和 /api/items）：
 *   那会带来两套发布流程、两套审核、两套推荐、两套治理。闲鱼的鱼塘
 *   正是因为社区与交易双线并行、治理成本失控而被关停。
 */
@Data
public class CreatePostRequest {

    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不能超过 100 字")
    private String title;

    @Size(max = 2000, message = "正文不能超过 2000 字")
    private String content;

    @Size(max = 9, message = "最多上传 9 张图片")
    private List<String> images;

    @Size(max = 5, message = "最多 5 个标签")
    private List<String> tags;

    /** ★ 可空。有值即在卖，无值即纯分享 */
    @Valid
    private ItemSpec item;
}
