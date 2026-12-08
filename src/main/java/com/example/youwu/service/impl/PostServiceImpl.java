package com.example.youwu.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.common.ContentGuard;
import com.example.youwu.data.event.EventTypes;
import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.dto.ItemSpec;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.Post;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.ItemMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.service.CounterService;
import com.example.youwu.service.OutboxService;
import com.example.youwu.service.PostInteractionService;
import com.example.youwu.service.PostService;
import com.example.youwu.vo.PostVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PostServiceImpl implements PostService {

    private final PostMapper postMapper;
    private final ItemMapper itemMapper;
    private final ContentGuard contentGuard;
    private final OutboxService outboxService;
    private final CounterService counterService;
    private final PostInteractionService postInteractionService;

    @Override
    @Transactional
    public Long createPost(Long userId, CreatePostRequest request) {
        // 机审在落库之前。违禁内容直接拒绝，不产生任何数据
        contentGuard.assertClean(request.getTitle(), request.getContent());
        if (request.getTags() != null) {
            request.getTags().forEach(contentGuard::assertClean);
        }

        // ★ 有 item 就先建商品，再让帖子引用它。
        //   两者在同一事务里，避免出现"有帖子但商品没建出来"的悬空引用。
        Long itemId = null;
        if (request.getItem() != null) {
            itemId = createItem(userId, request.getItem(), request.getTitle(), request.getContent());
        }

        Post post = new Post();
        post.setUserId(userId);
        post.setTitle(request.getTitle());
        post.setContent(request.getContent());
        post.setImages(request.getImages() == null ? List.of() : request.getImages());
        post.setTags(request.getTags() == null ? List.of() : request.getTags());
        post.setItemId(itemId);
        post.setStatus(Post.STATUS_PUBLISHED);
        post.setViewCount(0);
        post.setLikeCount(0);
        post.setCollectCount(0);
        post.setCommentCount(0);

        postMapper.insert(post);

        Map<String, Object> props = new HashMap<>();
        props.put("postId", post.getId());
        props.put("hasItem", itemId != null);
        if (itemId != null) {
            props.put("itemId", itemId);
        }
        outboxService.record(EventTypes.POST_CREATED, userId, "post", post.getId(),
                request.getItem() == null ? null : request.getItem().getPrice(), props);
        return post.getId();
    }

    @Override
    public PostVO getDetail(Long postId) {
        PostVO vo = postMapper.selectVoById(postId);
        if (vo == null) {
            throw BizException.notFound("帖子不存在或已删除");
        }
        // 浏览数走 Redis 计数，避免每次读都更新 MySQL 热点行；定时任务再落库
        counterService.incrementView(postId);
        postInteractionService.enrich(List.of(vo));
        return vo;
    }

    @Override
    public List<PostVO> listByUser(Long userId, int offset, int size) {
        List<PostVO> posts = postMapper.selectByUserId(userId, offset, clampSize(size));
        postInteractionService.enrich(posts);
        return posts;
    }

    @Override
    public List<PostVO> feed(int offset, int size, String keyword) {
        List<PostVO> posts = postMapper.selectFeed(
                Math.max(offset, 0), clampSize(size), normalizeKeyword(keyword));
        postInteractionService.enrich(posts);
        return posts;
    }

    /**
     * 搜索词做长度收敛，避免超长 LIKE 拖慢查询。
     * 这里不转义 % / _ —— 它们是 MySQL LIKE 的通配符，用户输入 "%"
     * 最多变成宽匹配，不会造成注入；真正防注入的是 #{} 参数绑定。
     */
    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String trimmed = keyword.trim();
        return trimmed.length() > 50 ? trimmed.substring(0, 50) : trimmed;
    }

    @Override
    public List<PostVO> feedFollowing(Long userId, int offset, int size) {
        List<PostVO> posts = postMapper.selectFollowingFeed(
                userId, Math.max(offset, 0), clampSize(size));
        postInteractionService.enrich(posts);
        return posts;
    }

    @Override
    @Transactional
    public Long attachItem(Long postId, Long userId, ItemSpec spec) {
        // user_id 进查询条件，越权天然查不到，不依赖后续的 Java 比对
        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .eq(Post::getId, postId)
                .eq(Post::getUserId, userId)
                .eq(Post::getStatus, Post.STATUS_PUBLISHED);
        Post post = postMapper.selectOne(wrapper);
        if (post == null) {
            throw BizException.notFound("帖子不存在或不属于你");
        }
        if (post.getItemId() != null) {
            throw BizException.conflict("该帖子已经挂了宝贝");
        }

        contentGuard.assertClean(spec.getCategory());
        Long itemId = createItem(userId, spec, post.getTitle(), post.getContent());

        post.setItemId(itemId);
        postMapper.updateById(post);

        Map<String, Object> props = new HashMap<>();
        props.put("postId", postId);
        props.put("itemId", itemId);
        outboxService.record(EventTypes.ITEM_ATTACHED, userId, "item", itemId,
                spec.getPrice(), props);
        return itemId;
    }

    @Override
    @Transactional
    public void deletePost(Long postId, Long userId) {
        // 逻辑删除：置状态而不是物理删除，保留数据用于审计与纠纷举证。
        // 条件更新保证只有作者本人能删，且重复删除的影响行数为 0。
        int affected = postMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Post>()
                        .eq(Post::getId, postId)
                        .eq(Post::getUserId, userId)
                        .eq(Post::getStatus, Post.STATUS_PUBLISHED)
                        .set(Post::getStatus, Post.STATUS_DELETED));
        if (affected == 0) {
            throw BizException.notFound("帖子不存在或无权删除");
        }

        outboxService.record(EventTypes.POST_DELETED, userId, "post", postId,
                null, Map.of("postId", postId));
    }

    private Long createItem(Long userId, ItemSpec spec, String fallbackTitle, String fallbackDesc) {
        Item item = new Item();
        item.setSellerId(userId);
        item.setTitle(truncate(fallbackTitle, 100));
        item.setDescription(fallbackDesc);
        item.setImages(List.of());
        item.setCategory(spec.getCategory());
        item.setPrice(spec.getPrice());
        item.setOriginalPrice(spec.getOriginalPrice());
        item.setConditionLv(spec.getConditionLv());
        item.setNegotiable(Boolean.FALSE.equals(spec.getNegotiable()) ? 0 : 1);
        item.setMinPrice(spec.getMinPrice());
        item.setDelivery(spec.getDelivery() == null ? 2 : spec.getDelivery());
        item.setStatus(Item.STATUS_ON_SALE);
        item.setVersion(0);

        itemMapper.insert(item);
        return item.getId();
    }

    /** 单页上限 50，防止前端传 size=100000 把库拖垮 */
    private int clampSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, 50);
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
