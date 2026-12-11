package com.fourdspace.admin.common.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 文件存储配置。
 *
 * @author 4dspace
 */
@Data
@ConfigurationProperties(prefix = "file")
public class FileProperties {

    /** 本地存储根目录 */
    private Path basePath = Path.of("data", "adm-files");

    /** 单文件大小上限 */
    private DataSize maxSize = DataSize.ofMegabytes(50);

    /** 允许上传的扩展名（小写，不含点） */
    private List<String> allowedExts = new ArrayList<>();

    /** 预览链接签名密钥；为空时启动生成随机密钥，重启后旧链接失效 */
    private String signSecret;

    /** 预览链接有效期（秒） */
    private long previewExpireSeconds = 600;
}
