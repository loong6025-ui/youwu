package com.example.youwu.service;

import com.example.youwu.dto.CreatePostRequest;
import com.example.youwu.vo.PostVO;

import java.util.List;

public interface PostService {

    /** 发布。返回新帖 ID */
    Long createPost(Long userId, CreatePostRequest request);

    /** 帖子详情。会累加浏览数 */
    PostVO getDetail(Long postId);

    /** 某用户的帖子列表（个人主页） */
    List<PostVO> listByUser(Long userId, int offset, int size);

    /** 发现流；keyword 为空时是普通信息流，非空时按标题/正文/标签/商品名过滤 */
    List<PostVO> feed(int offset, int size, String keyword);

    /** 关注流：只看当前用户关注的人的帖子 */
    List<PostVO> feedFollowing(Long userId, int offset, int size);

    /**
     * 给已有帖子补挂宝贝。
     * 这条路径支撑了一个重要场景：今天发的是纯分享，明天想卖了 ——
     * 不用重新发一条，打开开关就行。
     */
    Long attachItem(Long postId, Long userId, com.example.youwu.dto.ItemSpec spec);

    /** 删除自己的帖子 */
    void deletePost(Long postId, Long userId);
}
