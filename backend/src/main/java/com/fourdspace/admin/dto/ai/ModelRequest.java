package com.fourdspace.admin.dto.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ModelRequest(
        @Positive Long id,
        @NotBlank(message = "模型编码不能为空")
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}", message = "模型编码只能包含字母、数字和 . _ : / -，最长128位") String modelCode,
        @NotBlank(message = "模型名称不能为空") @Size(max = 64, message = "模型名称不能超过64个字符") String displayName,
        @NotNull(message = "请选择模型状态") @Min(0) @Max(1) Integer enabled,
        @NotNull(message = "排序不能为空") @Min(0) @Max(9999) Integer sortOrder
) {}
