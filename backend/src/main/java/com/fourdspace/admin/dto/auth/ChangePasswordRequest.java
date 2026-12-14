package com.fourdspace.admin.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "当前登录用户修改密码请求")
public record ChangePasswordRequest(
        @Schema(description = "当前密码；账号尚未设置本地密码时可为空")
        String oldPassword,

        @Schema(description = "新密码")
        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度需在6-64个字符之间")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{6,64}$", message = "密码需为6-64个字符且同时包含字母和数字")
        String newPassword
) {}
