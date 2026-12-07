package com.example.youwu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentChatRequest {

    @NotBlank(message = "question 不能为空")
    @Size(max = 500, message = "问题过长")
    private String question;
}
