package com.fourdspace.admin.dto.system.role;

import jakarta.validation.constraints.*;

public record RoleRequest(
        @Positive Long id,
        @NotBlank(message = "角色名称不能为空") @Size(max = 64, message = "角色名称不能超过64个字符") String roleName,
        @Size(max = 64, message = "英文名称不能超过64个字符") String roleNameEn,
        @NotBlank(message = "角色编码不能为空")
        @Pattern(regexp = "[a-z][a-z0-9:_-]{0,63}", message = "角色编码须以小写字母开头，只能包含小写字母、数字、冒号、下划线和短横线，最长64位") String roleCode,
        @NotNull(message = "请选择角色状态") @Min(0) @Max(1) Integer status,
        @NotNull(message = "排序不能为空") @Min(0) @Max(9999) Integer sortOrder,
        @Size(max = 255, message = "备注不能超过255个字符") String remark,
        @Min(0) Integer version
) {}
