package com.fourdspace.admin.dto.system.dept;

import jakarta.validation.constraints.*;

public record DeptRequest(
        @Positive(message = "部门 ID 不正确") Long id,
        @NotNull(message = "上级部门不能为空") @Min(value = 0, message = "上级部门不正确") Long parentId,
        @NotBlank(message = "部门编码不能为空")
        @Size(max = 64, message = "部门编码不能超过64个字符")
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$", message = "部门编码须以字母或数字开头，仅支持字母、数字、下划线和短横线")
        String deptCode,
        @NotBlank(message = "部门名称不能为空") @Size(max = 64, message = "部门名称不能超过64个字符") String deptName,
        @Size(max = 64, message = "英文名称不能超过64个字符") String deptNameEn,
        @NotNull(message = "排序不能为空") @Min(value = 0, message = "排序不能小于0")
        @Max(value = 9999, message = "排序不能大于9999") Integer sortOrder,
        @NotNull(message = "请选择部门状态") @Min(value = 0, message = "部门状态不正确")
        @Max(value = 1, message = "部门状态不正确") Integer status,
        @Size(max = 255, message = "备注不能超过255个字符") String remark,
        @Min(value = 0, message = "数据版本不正确") Integer version
) {
}
