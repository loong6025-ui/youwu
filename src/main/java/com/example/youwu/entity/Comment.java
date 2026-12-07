package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("comment")
public class Comment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long postId;

    private Long userId;

    private String content;

    /** 1 正常 2 已删除 */
    private Integer status;

    private LocalDateTime createTime;

    public static final int STATUS_NORMAL = 1;
    public static final int STATUS_DELETED = 2;
}
