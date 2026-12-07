package com.example.youwu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PetChatRequest {

    @NotBlank(message = "message 不能为空")
    @Size(max = 500, message = "消息最多 500 字")
    private String message;
}
