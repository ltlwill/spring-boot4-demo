package com.fourdspace.admin.dto.system.file;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 批量删除文件请求。
 *
 * @author 4dspace
 */
public record FileBatchDeleteRequest(
        @NotEmpty(message = "请选择要删除的文件")
        @Size(max = 200, message = "单次最多删除200个文件")
        List<@NotNull(message = "文件ID不能为空") Long> ids) {
}
