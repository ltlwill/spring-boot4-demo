package com.fourdspace.admin.dto.system.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfigUpdateRequest(
        @NotBlank(message = "配置值不能为空")
        @Size(max = 500, message = "配置值不能超过500个字符")
        String configValue
) {
}
