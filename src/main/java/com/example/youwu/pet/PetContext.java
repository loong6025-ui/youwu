package com.example.youwu.pet;

import com.example.youwu.entity.PetChatMessage;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 物灵的独立上下文协议。
 *
 * 一只物灵的上下文只包含：
 *   · 它自己的人格卡
 *   · 它自己的个性化记忆
 *   · 它自己的最近对话
 *
 * 不同 petId 的上下文不会混合；切换物灵就是切换这一整份上下文。
 */
public record PetContext(
        Long petId,
        PersonaCard persona,
        String memory,
        List<PetChatMessage> recentMessages
) {

    public String historyText() {
        if (recentMessages == null || recentMessages.isEmpty()) {
            return "（暂无历史对话）";
        }
        return recentMessages.stream()
                .map(message -> ("user".equals(message.getRole()) ? "用户：" : "你：")
                        + message.getContent())
                .collect(Collectors.joining("\n"));
    }
}
