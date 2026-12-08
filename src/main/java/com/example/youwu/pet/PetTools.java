package com.example.youwu.pet;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.Post;
import com.example.youwu.mapper.ItemMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.service.AgentTelemetry;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 物灵的只读站内工具。
 *
 * 工具返回的每一条都带 link（/p/{postId}），LLM 被要求在回答里使用
 * Markdown 链接，前端会把链接渲染成可点击的站内路由。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PetTools {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PostMapper postMapper;
    private final ItemMapper itemMapper;
    private final AgentTelemetry telemetry;

    @Tool(name = "searchPosts", description = "搜索站内公开帖子，返回标题、摘要、标签和可点击链接")
    public String searchPosts(
            @ToolParam(description = "关键词，例如 胶片、相机、键盘") String keyword) {
        telemetry.toolCalled("searchPosts");
        try {
            return json(queryPosts(keyword));
        } catch (Exception e) {
            return error("搜索帖子失败", e);
        }
    }

    @Tool(name = "searchItems", description = "搜索站内在售商品，可按关键词和最高价筛选，返回价格和可点击链接")
    public String searchItems(
            @ToolParam(description = "关键词，例如 胶片机、机械键盘；可为空") String keyword,
            @ToolParam(description = "最高价，单位元；不传表示不限", required = false) String maxPrice) {
        telemetry.toolCalled("searchItems");
        try {
            return json(queryItems(keyword, maxPrice));
        } catch (Exception e) {
            return error("搜索商品失败", e);
        }
    }

    @Tool(name = "getItemDetail", description = "查看某个在售商品的详情，包括描述、价格、成色和原帖链接")
    public String getItemDetail(@ToolParam(description = "商品ID") Long itemId) {
        telemetry.toolCalled("getItemDetail");
        try {
            Item item = itemMapper.selectById(itemId);
            if (item == null || item.getStatus() == null || item.getStatus() != Item.STATUS_ON_SALE) {
                return json(Map.of("error", "商品不存在或已下架"));
            }
            Post post = findPostByItem(item.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", item.getId());
            row.put("title", item.getTitle());
            row.put("description", item.getDescription());
            row.put("price", item.getPrice());
            row.put("originalPrice", item.getOriginalPrice());
            row.put("category", item.getCategory());
            row.put("conditionLv", item.getConditionLv());
            row.put("negotiable", item.getNegotiable());
            row.put("delivery", item.getDelivery());
            row.put("postId", post == null ? null : post.getId());
            row.put("link", post == null ? null : "/p/" + post.getId());
            return json(row);
        } catch (Exception e) {
            return error("查询商品失败", e);
        }
    }

    /** 规则降级：直接生成带 Markdown 链接的商品列表 */
    public String searchItemsText(String keyword, String maxPrice) {
        List<Map<String, Object>> rows = queryItems(keyword, maxPrice);
        if (rows.isEmpty()) {
            return "没有找到符合条件的商品。";
        }
        return rows.stream()
                .map(row -> "- " + linkedTitle(row) + " ¥" + row.get("price"))
                .collect(Collectors.joining("\n"));
    }

    /** 规则降级：直接生成带 Markdown 链接的帖子列表 */
    public String searchPostsText(String keyword) {
        List<Map<String, Object>> rows = queryPosts(keyword);
        if (rows.isEmpty()) {
            return "没有找到相关帖子。";
        }
        return rows.stream()
                .map(row -> "- " + linkedTitle(row) + " — " + row.get("excerpt"))
                .collect(Collectors.joining("\n"));
    }

    private List<Map<String, Object>> queryPosts(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        LambdaQueryWrapper<Post> query = new LambdaQueryWrapper<Post>()
                .eq(Post::getStatus, Post.STATUS_PUBLISHED);
        if (!kw.isBlank()) {
            query.and(w -> w.like(Post::getTitle, kw).or().like(Post::getContent, kw));
        }
        query.orderByDesc(Post::getCreateTime).last("LIMIT 5");

        return postMapper.selectList(query).stream()
                .map(post -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", post.getId());
                    row.put("title", post.getTitle());
                    row.put("excerpt", excerpt(post.getContent()));
                    row.put("tags", post.getTags());
                    row.put("hasItem", post.getItemId() != null);
                    row.put("createTime", post.getCreateTime());
                    row.put("link", "/p/" + post.getId());
                    return row;
                })
                .toList();
    }

    private List<Map<String, Object>> queryItems(String keyword, String maxPrice) {
        String kw = keyword == null ? "" : keyword.trim();
        LambdaQueryWrapper<Item> query = new LambdaQueryWrapper<Item>()
                .eq(Item::getStatus, Item.STATUS_ON_SALE);
        if (!kw.isBlank()) {
            query.and(w -> w.like(Item::getTitle, kw).or().like(Item::getCategory, kw));
        }
        if (maxPrice != null && !maxPrice.isBlank()) {
            try {
                query.le(Item::getPrice, new BigDecimal(maxPrice.trim()));
            } catch (NumberFormatException ignored) {
                // 模型传了非数字，忽略价格条件
            }
        }
        query.orderByAsc(Item::getPrice).last("LIMIT 5");

        return itemMapper.selectList(query).stream()
                .map(item -> {
                    Post post = findPostByItem(item.getId());
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", item.getId());
                    row.put("title", item.getTitle());
                    row.put("price", item.getPrice());
                    row.put("category", item.getCategory());
                    row.put("conditionLv", item.getConditionLv());
                    row.put("negotiable", item.getNegotiable());
                    row.put("delivery", item.getDelivery());
                    row.put("postId", post == null ? null : post.getId());
                    row.put("link", post == null ? null : "/p/" + post.getId());
                    return row;
                })
                .toList();
    }

    private Post findPostByItem(Long itemId) {
        return postMapper.selectOne(new LambdaQueryWrapper<Post>()
                .eq(Post::getItemId, itemId)
                .eq(Post::getStatus, Post.STATUS_PUBLISHED)
                .last("LIMIT 1"));
    }

    private String linkedTitle(Map<String, Object> row) {
        String title = String.valueOf(row.get("title"));
        Object link = row.get("link");
        return link == null ? title : "[" + title + "](" + link + ")";
    }

    private String excerpt(String content) {
        if (content == null) {
            return "";
        }
        String clean = content.replaceAll("\\s+", " ").trim();
        return clean.length() <= 40 ? clean : clean.substring(0, 40) + "…";
    }

    private String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private String error(String prefix, Exception e) {
        log.warn("{}: {}", prefix, e.getMessage());
        return json(Map.of("error", prefix + "：" + e.getMessage()));
    }
}
