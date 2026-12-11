package com.fourdspace.admin.common.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 文件存储配置注册。
 *
 * @author 4dspace
 */
@Configuration
@EnableConfigurationProperties(FileProperties.class)
public class FileStorageConfig {
}
