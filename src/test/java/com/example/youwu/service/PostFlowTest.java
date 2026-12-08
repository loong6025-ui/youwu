package com.example.youwu.service;

import com.example.youwu.common.ContentGuard;
import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.dto.ItemSpec;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.Post;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.ItemMapper;
import com.example.youwu.mapper.PostMapper;
import com.example.youwu.vo.PostVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * M1 核心验证：一个发布入口承载两种内容。
 *
 * item 字段有值即在卖，无值即纯分享 —— 这是整个产品的核心抽象，
 * 也是避开"交易区 + 社区区"双引擎（闲鱼鱼塘的失败路径）的关键。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PostFlowTest {

    /** 由 @BeforeEach 从数据库实际生成的主键赋值，不能写死 —— 建表用的是自增主键 */
    private Long AUTHOR;
    private Long OTHER;

    @Autowired
    private PostService postService;

    @Autowired
    private PostMapper postMapper;

    @Autowired
    private ItemMapper itemMapper;

    @Autowired
    private ContentGuard contentGuard;

    @Autowired
    private com.example.youwu.mapper.UserMapper userMapper;

    /**
     * 信息流查询 INNER JOIN 了 user 表，所以测试作者必须先存在，
     * 否则帖子会被 JOIN 过滤掉、查不到。这本身也验证了 JOIN 的条件是对的。
     */
    @org.junit.jupiter.api.BeforeEach
    void 准备作者() {
        AUTHOR = 建测试用户("m1_author");
        OTHER = 建测试用户("m1_other");
    }

    private Long 建测试用户(String username) {
        com.example.youwu.entity.User u = new com.example.youwu.entity.User();
        u.setUsername(username);
        // 测试用占位哈希，不参与任何密码校验
        u.setPassword("$2a$10$placeholder-hash-not-used-in-tests");
        u.setNickname("测试用户");
        u.setCreditScore(100);
        u.setStatus(0);
        userMapper.insert(u);
        return u.getId();
    }

    // ---------------------------------------------------------------- 核心分叉

    @Test
    @DisplayName("不带 item 发布 → 纯分享帖，不产生任何商品记录")
    void 纯分享帖() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("今天天气真好");
        req.setContent("随便拍拍");
        req.setImages(List.of("/uploads/a.jpg"));
        req.setTags(List.of("日常"));
        req.setItem(null);   // ★ 不卖

        Long postId = postService.createPost(AUTHOR, req);

        Post post = postMapper.selectById(postId);
        assertThat(post.getItemId()).as("纯分享帖不应关联任何宝贝").isNull();

        PostVO vo = postService.getDetail(postId);
        assertThat(vo.isForSale()).isFalse();
        assertThat(vo.getPrice()).isNull();
    }

    @Test
    @DisplayName("带 item 发布 → 同一接口产生商品记录，信息流里带价格")
    void 带宝贝的帖子() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("出个吃灰的胶片机");
        req.setContent("去年冲动买的，拍了两卷就吃灰了");
        req.setItem(itemSpec("450.00", 9));

        Long postId = postService.createPost(AUTHOR, req);

        Post post = postMapper.selectById(postId);
        assertThat(post.getItemId()).isNotNull();

        Item item = itemMapper.selectById(post.getItemId());
        assertThat(item).isNotNull();
        assertThat(item.getPrice()).isEqualByComparingTo("450.00");
        assertThat(item.getStatus()).isEqualTo(Item.STATUS_ON_SALE);
        assertThat(item.getSellerId()).isEqualTo(AUTHOR);

        PostVO vo = postService.getDetail(postId);
        assertThat(vo.isForSale()).isTrue();
        assertThat(vo.getPrice()).isEqualByComparingTo("450.00");
    }

    @Test
    @DisplayName("纯分享帖可以事后补挂宝贝，不用重新发帖")
    void 补挂宝贝() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("我的相机");
        req.setContent("先发个日常");
        Long postId = postService.createPost(AUTHOR, req);
        assertThat(postMapper.selectById(postId).getItemId()).isNull();

        postService.attachItem(postId, AUTHOR, itemSpec("380.00", 8));

        Post post = postMapper.selectById(postId);
        assertThat(post.getItemId()).isNotNull();
        assertThat(postService.getDetail(postId).isForSale()).isTrue();
    }

    @Test
    @DisplayName("不能给别人补挂宝贝，也不能重复挂")
    void 补挂的越权与幂等() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("测试");
        Long postId = postService.createPost(AUTHOR, req);

        assertThatThrownBy(() -> postService.attachItem(postId, OTHER, itemSpec("100.00", 5)))
                .isInstanceOf(BizException.class);

        postService.attachItem(postId, AUTHOR, itemSpec("100.00", 5));
        assertThatThrownBy(() -> postService.attachItem(postId, AUTHOR, itemSpec("200.00", 5)))
                .isInstanceOf(BizException.class);
    }

    // ---------------------------------------------------------------- 信息流

    @Test
    @DisplayName("信息流里纯分享与在卖内容混排在一起")
    void 信息流混排() {
        CreatePostRequest 分享 = new CreatePostRequest();
        分享.setTitle("一条纯分享");
        postService.createPost(AUTHOR, 分享);

        CreatePostRequest 卖货 = new CreatePostRequest();
        卖货.setTitle("一件在卖的");
        卖货.setItem(itemSpec("199.00", 7));
        postService.createPost(AUTHOR, 卖货);

        List<PostVO> feed = postService.feed(0, 50, null);

        List<PostVO> mine = feed.stream()
                .filter(p -> AUTHOR.equals(p.getUserId()))
                .toList();
        assertThat(mine).hasSize(2);
        assertThat(mine).anyMatch(PostVO::isForSale);
        assertThat(mine).anyMatch(p -> !p.isForSale());
    }

    @Test
    @DisplayName("发现流支持关键词搜索，只返回匹配内容")
    void 搜索发现流() {
        String keyword = "搜索词" + UUID.randomUUID().toString().substring(0, 8);
        CreatePostRequest 匹配 = new CreatePostRequest();
        匹配.setTitle(keyword + "胶片机");
        匹配.setContent("复古相机");
        postService.createPost(AUTHOR, 匹配);

        CreatePostRequest 不匹配 = new CreatePostRequest();
        不匹配.setTitle("机械键盘");
        不匹配.setContent("轴体手感");
        postService.createPost(AUTHOR, 不匹配);

        List<PostVO> result = postService.feed(0, 50, keyword);

        assertThat(result).extracting(PostVO::getTitle)
                .contains(keyword + "胶片机")
                .doesNotContain("机械键盘");
        assertThat(postService.feed(0, 50, "不存在" + UUID.randomUUID())).isEmpty();
    }

    // ---------------------------------------------------------------- 越权

    @Test
    @DisplayName("删除他人的帖子会被拒绝")
    void 删除越权() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("别动我");
        Long postId = postService.createPost(AUTHOR, req);

        assertThatThrownBy(() -> postService.deletePost(postId, OTHER))
                .isInstanceOf(BizException.class);

        // 帖子仍在
        assertThat(postMapper.selectById(postId).getStatus())
                .isEqualTo(Post.STATUS_PUBLISHED);
    }

    @Test
    @DisplayName("删除自己的帖子是逻辑删除，数据保留")
    void 逻辑删除() {
        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("删掉这个");
        Long postId = postService.createPost(AUTHOR, req);

        postService.deletePost(postId, AUTHOR);

        Post post = postMapper.selectById(postId);
        assertThat(post).as("数据应保留用于审计与纠纷举证").isNotNull();
        assertThat(post.getStatus()).isEqualTo(Post.STATUS_DELETED);

        assertThatThrownBy(() -> postService.getDetail(postId))
                .isInstanceOf(BizException.class);
    }

    // ---------------------------------------------------------------- 内容安全

    @Test
    @DisplayName("发布内容里带联系方式会被拦截")
    void 导流被拦截() {
        assertThat(contentGuard.inspect("加我微信 abc12345 详聊")).isNotEmpty();
        assertThat(contentGuard.inspect("联系 13812345678")).isNotEmpty();
        assertThat(contentGuard.inspect("QQ: 123456789")).isNotEmpty();
        assertThat(contentGuard.inspect("https://taobao.com/xxx")).isNotEmpty();

        CreatePostRequest req = new CreatePostRequest();
        req.setTitle("好货");
        req.setContent("想要的加我微信 zhang123456");
        assertThatThrownBy(() -> postService.createPost(AUTHOR, req))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("联系方式");
    }

    @Test
    @DisplayName("正常内容不被误拦")
    void 正常内容通过() {
        assertThat(contentGuard.inspect("这台相机成色很好，450 出，可小刀")).isEmpty();
        assertThat(contentGuard.inspect("去年买的，用了三个月就吃灰了")).isEmpty();
    }

    // ---------------------------------------------------------------- 工具

    private ItemSpec itemSpec(String price, Integer condition) {
        ItemSpec spec = new ItemSpec();
        spec.setPrice(new BigDecimal(price));
        spec.setConditionLv(condition);
        spec.setNegotiable(Boolean.TRUE);
        spec.setMinPrice(new BigDecimal(price).multiply(new BigDecimal("0.9")));
        spec.setDelivery(2);
        return spec;
    }
}
