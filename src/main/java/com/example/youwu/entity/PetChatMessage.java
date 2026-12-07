package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物灵对话消息。上下文按 pet_id 隔离，不同物灵互不可见。
 */
@Data
@TableName("pet_chat_message")
public class PetChatMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long petId;

    private Long userId;

    /** user / pet */
    private String role;

    private String content;

    /** spring-ai / rule-based */
    private String mode;

    private LocalDateTime createTime;
}
