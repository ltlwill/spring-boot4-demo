package com.fourdspace.admin.dto.system.user;

import jakarta.validation.constraints.*;

public record UserRequest(
        @Positive Long id,
        @NotBlank(message = "用户名不能为空") @Size(max = 64, message = "用户名不能超过64个字符") String username,
        @Size(max = 64, message = "昵称不能超过64个字符") String nickname,
        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
        @Size(max = 32, message = "手机号不能超过32个字符") String phone,
        @Min(value = 0, message = "性别取值不正确") @Max(value = 2, message = "性别取值不正确") Integer gender,
        @Email(message = "邮箱格式不正确") @Size(max = 128, message = "邮箱不能超过128个字符") String email,
        @Size(max = 200, message = "备注不能超过200个字符") String remark,
        @Positive(message = "部门不正确") Long deptId,
        @NotNull(message = "请选择用户状态") @Min(0) @Max(1) Integer status,
        @Min(0) Integer version,
        @Size(min = 6, max = 64, message = "密码长度需在6-64个字符之间")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{6,64}$", message = "密码需为6-64个字符且同时包含字母和数字") String password
) {}
