package com.example.youwu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GeneratePersonaRequest {

    @NotBlank(message = "description 不能为空")
    @Size(max = 200, message = "描述最多 200 字")
    private String description;
}
