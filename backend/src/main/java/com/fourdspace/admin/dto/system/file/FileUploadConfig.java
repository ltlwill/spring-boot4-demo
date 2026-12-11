package com.fourdspace.admin.dto.system.file;

import java.util.List;

/**
 * 前端上传前校验所需的服务端配置。
 *
 * @param maxSize     单文件大小上限（字节）
 * @param allowedExts 允许上传的扩展名（小写，不含点）
 */
public record FileUploadConfig(long maxSize, List<String> allowedExts) {
}
