package com.fourdspace.admin.dto.system.dict;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DictTypeRequest(
        @Positive Long id,
        @NotBlank(message = "字典编码不能为空")
        @Pattern(regexp = "[a-z][a-z0-9_]{0,63}", message = "字典编码须以小写字母开头，只能包含小写字母、数字和下划线，最长64位") String dictCode,
        @NotBlank(message = "字典名称不能为空") @Size(max = 64, message = "字典名称不能超过64个字符") String dictName,
        @Size(max = 64, message = "英文名称不能超过64个字符") String dictNameEn,
        @NotNull(message = "请选择字典状态") @Min(0) @Max(1) Integer status,
        @NotNull(message = "排序不能为空") @Min(0) @Max(9999) Integer sortOrder,
        @Size(max = 255, message = "备注不能超过255个字符") String remark
) {}
