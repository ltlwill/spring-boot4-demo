package com.fourdspace.admin.dto.system.dict;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DictItemRequest(
        @Positive Long id,
        @NotBlank(message = "字典标签不能为空") @Size(max = 64, message = "字典标签不能超过64个字符") String itemLabel,
        @Size(max = 64, message = "英文标签不能超过64个字符") String itemLabelEn,
        @NotBlank(message = "字典值不能为空")
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_.-]{0,63}", message = "字典值只能包含字母、数字、下划线、点和短横线，最长64位") String itemValue,
        @Pattern(regexp = "^(default|success|warning|error|info)?$", message = "标签样式不正确") String tagType,
        @NotNull(message = "请选择字典项状态") @Min(0) @Max(1) Integer status,
        @NotNull(message = "排序不能为空") @Min(0) @Max(9999) Integer sortOrder
) {}
