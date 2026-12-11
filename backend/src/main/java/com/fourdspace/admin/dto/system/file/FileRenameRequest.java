package com.fourdspace.admin.dto.system.file;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "文件重命名请求")
public record FileRenameRequest(
        @Schema(description = "新文件名（含扩展名，扩展名不可修改）")
        @NotBlank(message = "文件名不能为空")
        @Size(max = 255, message = "文件名长度不能超过255个字符")
        String originalName) {
}
