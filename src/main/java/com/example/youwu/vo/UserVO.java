package com.example.youwu.vo;

import com.example.youwu.entity.User;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户对外视图。
 *
 * ★ 存在的意义就是【不包含 password 字段】。
 *   原实现若把 User 实体直接返回，BCrypt 哈希会随响应一起泄露。
 *   这是 CLAUDE.md 里"entity 绝不直接作为接口返回值"这条规矩的具体落地。
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String avatarUrl;
    private String bio;
    private Integer creditScore;
    /** 前端据此决定是否展示数据看板/数据助手入口 */
    private String role;
    private LocalDateTime createTime;

    public static UserVO from(User user) {
        if (user == null) {
            return null;
        }
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setBio(user.getBio());
        vo.setCreditScore(user.getCreditScore());
        vo.setRole(user.getRole() == null ? "USER" : user.getRole());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
