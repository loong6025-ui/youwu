package com.example.youwu.vo;

/**
 * 数据 Agent 回答。
 * mode 用于告诉前端本次是真实大模型还是规则降级。
 */
public record AgentChatResponse(String answer, String mode) {
}
