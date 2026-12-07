package com.example.youwu.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CommentVO {

    private Long id;

    private Long postId;

    private Long userId;

    private String authorNickname;

    private String authorAvatar;

    private String content;

    private LocalDateTime createTime;
}
