package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.entity.Follow;
import com.example.youwu.entity.User;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.FollowMapper;
import com.example.youwu.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 关注关系。关注/取关都是幂等的：重复调用只改变一次状态。
 */
@Service
@RequiredArgsConstructor
public class FollowService {

    private final FollowMapper followMapper;
    private final UserMapper userMapper;

    @Transactional
    public boolean toggle(Long followerId, Long followeeId) {
        if (followerId.equals(followeeId)) {
            throw BizException.badRequest("不能关注自己");
        }
        User target = userMapper.selectById(followeeId);
        if (target == null) {
            throw BizException.notFound("用户不存在");
        }

        Follow existing = followMapper.selectOne(new LambdaQueryWrapper<Follow>()
                .eq(Follow::getFollowerId, followerId)
                .eq(Follow::getFolloweeId, followeeId));
        if (existing == null) {
            Follow follow = new Follow();
            follow.setFollowerId(followerId);
            follow.setFolloweeId(followeeId);
            try {
                followMapper.insert(follow);
            } catch (DuplicateKeyException ignored) {
                // 并发重复关注
            }
            return true;
        }
        followMapper.deleteById(existing.getId());
        return false;
    }
}
