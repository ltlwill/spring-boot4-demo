package com.fourdspace.admin.controller.system.file;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.storage.FileProperties;
import com.fourdspace.admin.common.storage.FileSignature;
import com.fourdspace.admin.common.storage.FileStorage;
import com.fourdspace.admin.dto.system.file.FileBatchDeleteRequest;
import com.fourdspace.admin.dto.system.file.FileRenameRequest;
import com.fourdspace.admin.dto.system.file.FileUploadConfig;
import com.fourdspace.admin.entity.system.file.SysFile;
import com.fourdspace.admin.service.system.config.SysConfigService;
import com.fourdspace.admin.service.system.file.SysFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 文件管理接口。
 *
 * <p>除签名预览 {@code /files/{id}/view} 外均需登录与对应权限；
 * 预览链接免登录，仅校验签名与有效期，支持 Range 拖动播放。</p>
 *
 * @author 4dspace
 */
@Tag(name = "文件管理", description = "文件上传、查询、下载与签名预览")
@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class SysFileController {

    /**
     * 可在预览入口直接打开的类型，统一按纯文本返回，避免 HTML/JS 在应用同源下执行。
     */
    private static final Set<String> INLINE_TEXT_EXTS = Set.of(
            "html", "htm", "js", "css", "java", "cmd", "bat", "json", "yml", "yaml", "sh");

    private final SysFileService fileService;
    private final FileSignature fileSignature;
    private final FileProperties properties;
    private final FileStorage fileStorage;
    private final SysConfigService sysConfigService;

    @Operation(summary = "上传文件")
    @SaCheckPermission("file:upload")
    @OperLog(module = "文件管理", action = "上传文件", type = OperType.CREATE)
    @PostMapping("/upload")
    public R<SysFile> upload(@RequestParam("file") MultipartFile file,
                             @RequestParam(required = false) String bizType,
                             @RequestParam(required = false) String bizId) {
        return R.ok(fileService.upload(file, bizType, bizId, StpUtil.getLoginIdAsLong()));
    }

    @Operation(summary = "上传配置（大小上限与允许的扩展名）")
    @SaCheckPermission("file:upload")
    @GetMapping("/config")
    public R<FileUploadConfig> config() {
        return R.ok(new FileUploadConfig(sysConfigService.getUploadMaxSizeBytes(),
                List.copyOf(sysConfigService.getAllowedExts())));
    }

    @Operation(summary = "分页查询文件")
    @SaCheckPermission("file:list")
    @GetMapping("/page")
    public R<IPage<SysFile>> page(@RequestParam(defaultValue = "1") long current,
                                  @RequestParam(defaultValue = "10") long size,
                                  @RequestParam(required = false) String originalName,
                                  @RequestParam(required = false) String ext,
                                  @RequestParam(required = false) String bizType,
                                  @RequestParam(required = false) String bizId) {
        return R.ok(fileService.page(current, size, originalName, ext, bizType, bizId));
    }

    @Operation(summary = "重命名文件（扩展名不可修改）")
    @SaCheckPermission("file:update")
    @OperLog(module = "文件管理", action = "重命名文件", type = OperType.UPDATE)
    @PutMapping("/{id}")
    public R<Boolean> rename(@PathVariable long id, @Valid @RequestBody FileRenameRequest request) {
        return R.ok(fileService.rename(id, request));
    }

    @Operation(summary = "删除文件")
    @SaCheckPermission("file:delete")
    @OperLog(module = "文件管理", action = "删除文件", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(fileService.delete(id));
    }

    @Operation(summary = "批量删除文件")
    @SaCheckPermission("file:delete")
    @OperLog(module = "文件管理", action = "批量删除文件", type = OperType.DELETE)
    @PostMapping("/batch-delete")
    public R<Integer> batchRemove(@Valid @RequestBody FileBatchDeleteRequest request) {
        return R.ok(fileService.deleteBatch(request.ids()));
    }

    @Operation(summary = "下载文件")
    @SaCheckPermission("file:download")
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable long id) {
        SysFile file = fileService.require(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaTypeOf(file))
                .body(new FileSystemResource(fileStorage.path(file.getStorageKey())));
    }

    @Operation(summary = "生成临时预览链接")
    @SaCheckPermission("file:list")
    @GetMapping("/{id}/preview-url")
    public R<String> previewUrl(@PathVariable long id, HttpServletRequest request) {
        fileService.require(id);
        long exp = System.currentTimeMillis() / 1000 + properties.getPreviewExpireSeconds();
        String sig = fileSignature.sign(id, exp);
        return R.ok(request.getContextPath() + "/files/" + id + "/view?exp=" + exp + "&sig=" + sig);
    }

    @Operation(summary = "签名预览（免登录，支持 Range）")
    @GetMapping("/{id}/view")
    public ResponseEntity<Resource> view(@PathVariable long id,
                                         @RequestParam long exp,
                                         @RequestParam String sig,
                                         @RequestHeader(value = HttpHeaders.RANGE, required = false) String range)
            throws IOException {
        if (!fileSignature.verify(id, exp, sig)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        SysFile file = fileService.find(id);
        if (file == null || !fileStorage.exists(file.getStorageKey())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        Path path = fileStorage.path(file.getStorageKey());
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(file.getOriginalName(), StandardCharsets.UTF_8)
                .build();

        if (StrUtil.isBlank(range)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(previewMediaTypeOf(file))
                    .body(new FileSystemResource(path));
        }

        long total = Files.size(path);
        List<HttpRange> ranges = HttpRange.parseRanges(range);
        HttpRange httpRange = ranges.get(0);
        long start = httpRange.getRangeStart(total);
        long end = httpRange.getRangeEnd(total);
        long count = end - start + 1;
        InputStream in = Files.newInputStream(path);
        in.skipNBytes(start);
        Resource body = new InputStreamResource(bounded(in, count)) {
            @Override
            public long contentLength() {
                return count;
            }
        };
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + total)
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(count)
                .contentType(previewMediaTypeOf(file))
                .body(body);
    }

    private MediaType previewMediaTypeOf(SysFile file) {
        String ext = StrUtil.blankToDefault(file.getExt(), "").trim().toLowerCase(Locale.ROOT);
        if (INLINE_TEXT_EXTS.contains(ext)) {
            return MediaType.parseMediaType("text/plain;charset=UTF-8");
        }
        return mediaTypeOf(file);
    }

    private MediaType mediaTypeOf(SysFile file) {
        try {
            return MediaType.parseMediaType(file.getContentType());
        } catch (RuntimeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private static InputStream bounded(InputStream in, long limit) {
        return new FilterInputStream(in) {
            private long remaining = limit;

            @Override
            public int read() throws IOException {
                if (remaining <= 0) {
                    return -1;
                }
                int b = super.read();
                if (b >= 0) {
                    remaining--;
                }
                return b;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                if (remaining <= 0) {
                    return -1;
                }
                int n = super.read(buffer, offset, (int) Math.min(length, remaining));
                if (n > 0) {
                    remaining -= n;
                }
                return n;
            }
        };
    }
}
