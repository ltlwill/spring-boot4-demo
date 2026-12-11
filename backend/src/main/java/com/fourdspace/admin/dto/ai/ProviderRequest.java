package com.fourdspace.admin.dto.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProviderRequest(
        @Positive Long id,
        @NotBlank(message = "供应商编码不能为空")
        @Pattern(regexp = "[a-z][a-z0-9_-]{0,63}", message = "供应商编码须以小写字母开头，只能包含小写字母、数字、下划线和短横线，最长64位") String providerCode,
        @NotBlank(message = "供应商名称不能为空") @Size(max = 64, message = "供应商名称不能超过64个字符") String providerName,
        @NotBlank(message = "接口地址不能为空")
        @Pattern(regexp = "https?://.+", message = "接口地址必须是 http:// 或 https:// 开头的有效地址")
        @Size(max = 255, message = "接口地址不能超过255个字符") String baseUrl,
        @Size(max = 512, message = "API Key 长度不合法") String apiKey,
        Boolean clearApiKey,
        @NotNull(message = "请选择供应商状态") @Min(0) @Max(1) Integer enabled,
        @NotNull(message = "排序不能为空") @Min(0) @Max(9999) Integer sortOrder,
        @Size(max = 200, message = "备注不能超过200个字符") String remark,
        @Size(max = 255, message = "Logo 地址不能超过255个字符") String logoUrl
) {}
