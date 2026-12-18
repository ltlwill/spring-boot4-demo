package com.fourdspace.admin.service.system.file;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.api.ResultCode;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.common.storage.FileStorage;
import com.fourdspace.admin.dto.system.file.FileRenameRequest;
import com.fourdspace.admin.entity.system.file.SysFile;
import com.fourdspace.admin.mapper.system.file.SysFileMapper;
import com.fourdspace.admin.service.system.config.SysConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 文件管理：上传落盘、分页查询、重命名、删除与签名预览。
 *
 * @author 4dspace
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysFileService {

    private static final Pattern EXT_PATTERN = Pattern.compile("^[a-z0-9]{1,16}$");
    private static final DateTimeFormatter MONTH_DIR = DateTimeFormatter.ofPattern("yyyy/MM");
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_BIZ_LENGTH = 64;

    private final SysFileMapper fileMapper;
    private final FileStorage fileStorage;
    private final SysConfigService sysConfigService;

    @Transactional(rollbackFor = Exception.class)
    public SysFile upload(MultipartFile file, String bizType, String bizId, Long uploaderId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的文件");
        }
        long maxBytes = sysConfigService.getUploadMaxSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new BusinessException("文件大小不能超过 " + FileUtil.readableFileSize(maxBytes));
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        if (StrUtil.isBlank(originalName)) {
            throw new BusinessException("文件名不能为空");
        }
        if (originalName.length() > MAX_NAME_LENGTH) {
            throw new BusinessException("文件名长度不能超过255个字符");
        }
        String ext = extOf(originalName);
        if (!isAllowed(ext)) {
            throw new BusinessException("不支持的文件类型：" + (ext.isEmpty() ? "未知" : ext));
        }
        String type = trimToNull(bizType);
        String businessId = trimToNull(bizId);
        if (type != null && type.length() > MAX_BIZ_LENGTH) {
            throw new BusinessException("业务类型长度不能超过64个字符");
        }
        if (businessId != null && businessId.length() > MAX_BIZ_LENGTH) {
            throw new BusinessException("业务ID长度不能超过64个字符");
        }

        String storageKey = LocalDate.now().format(MONTH_DIR) + "/" + IdUtil.simpleUUID() + "." + ext;
        try (InputStream in = file.getInputStream()) {
            fileStorage.put(storageKey, in);
        } catch (IOException e) {
            log.error("文件写入失败: {}", storageKey, e);
            throw new BusinessException("文件保存失败，请稍后重试");
        }

        SysFile entity = new SysFile();
        entity.setOriginalName(originalName);
        entity.setStorageKey(storageKey);
        entity.setContentType(contentTypeOf(file.getContentType()));
        entity.setExt(ext);
        entity.setSize(file.getSize());
        entity.setBizType(type);
        entity.setBizId(businessId);
        entity.setUploaderId(uploaderId);
        try {
            fileMapper.insert(entity);
        } catch (RuntimeException e) {
            try {
                fileStorage.delete(storageKey);
            } catch (RuntimeException ignored) {
                // 清理失败仅记录孤儿文件
            }
            throw e;
        }
        return entity;
    }

    public IPage<SysFile> page(long current, long size, String originalName, String ext,
                               String bizType, String bizId) {
        if (current < 1 || size < 1 || size > 100) {
            throw new BusinessException("分页参数不正确");
        }
        String name = StrUtil.trimToNull(originalName);
        String extFilter = StrUtil.trimToNull(ext);
        extFilter = extFilter == null ? null : extFilter.toLowerCase(Locale.ROOT);
        String type = StrUtil.trimToNull(bizType);
        String businessId = StrUtil.trimToNull(bizId);
        return fileMapper.selectPage(new Page<>(current, size), Wrappers.<SysFile>lambdaQuery()
                .like(name != null, SysFile::getOriginalName, name)
                .eq(extFilter != null, SysFile::getExt, extFilter)
                .eq(type != null, SysFile::getBizType, type)
                .eq(businessId != null, SysFile::getBizId, businessId)
                .orderByDesc(SysFile::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean rename(long id, FileRenameRequest request) {
        SysFile existing = require(id);
        String name = sanitizeName(request.originalName());
        if (StrUtil.isBlank(name)) {
            throw new BusinessException("文件名不能为空");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BusinessException("文件名长度不能超过255个字符");
        }
        if (!extOf(name).equalsIgnoreCase(existing.getExt())) {
            throw new BusinessException("文件扩展名不可修改");
        }
        int updated = fileMapper.update(null, Wrappers.<SysFile>lambdaUpdate()
                .eq(SysFile::getId, id)
                .set(SysFile::getOriginalName, name)
                .set(SysFile::getUpdateTime, LocalDateTime.now()));
        checkChanged(updated);
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean delete(long id) {
        SysFile existing = require(id);
        checkChanged(fileMapper.deleteById(id));
        try {
            fileStorage.delete(existing.getStorageKey());
        } catch (RuntimeException e) {
            log.warn("删除物理文件失败: {}", existing.getStorageKey(), e);
        }
        return true;
    }

    /**
     * 批量删除，跳过不存在或已被删除的文件，返回实际删除数量。
     */
    @Transactional(rollbackFor = Exception.class)
    public int deleteBatch(List<Long> ids) {
        List<Long> targets = ids.stream().filter(Objects::nonNull).distinct().toList();
        int removed = 0;
        for (Long id : targets) {
            SysFile existing = fileMapper.selectById(id);
            if (existing == null || fileMapper.deleteById(id) != 1) {
                continue;
            }
            removed++;
            try {
                fileStorage.delete(existing.getStorageKey());
            } catch (RuntimeException e) {
                log.warn("删除物理文件失败: {}", existing.getStorageKey(), e);
            }
        }
        return removed;
    }

    public SysFile find(long id) {
        return fileMapper.selectById(id);
    }

    public SysFile require(long id) {
        SysFile file = find(id);
        if (file == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "文件不存在或已删除");
        }
        return file;
    }

    private String sanitizeName(String name) {
        if (name == null) {
            return "";
        }
        String normalized = name.replace('\\', '/');
        String base = normalized.substring(normalized.lastIndexOf('/') + 1);
        return base.replaceAll("\\p{Cntrl}", "").trim();
    }

    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean isAllowed(String ext) {
        if (!EXT_PATTERN.matcher(ext).matches()) {
            return false;
        }
        List<String> allowed = sysConfigService.getAllowedExts();
        return allowed != null && allowed.stream()
                .anyMatch(item -> ext.equalsIgnoreCase(StrUtil.trim(item)));
    }

    private String contentTypeOf(String contentType) {
        String value = StrUtil.blankToDefault(contentType, "application/octet-stream").trim();
        return value.length() > 128 ? "application/octet-stream" : value;
    }

    private static String trimToNull(String value) {
        String trimmed = StrUtil.trimToNull(value);
        return trimmed;
    }

    private void checkChanged(int count) {
        if (count != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }
}
