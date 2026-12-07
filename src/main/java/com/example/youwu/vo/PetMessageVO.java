package com.example.youwu.vo;

import com.example.youwu.entity.PetChatMessage;

import java.time.LocalDateTime;

public record PetMessageVO(
        Long id,
        String role,
        String content,
        String mode,
        LocalDateTime createTime
) {

    public static PetMessageVO from(PetChatMessage message) {
        return new PetMessageVO(
                message.getId(),
                message.getRole(),
                message.getContent(),
                message.getMode(),
                message.getCreateTime()
        );
    }
}
