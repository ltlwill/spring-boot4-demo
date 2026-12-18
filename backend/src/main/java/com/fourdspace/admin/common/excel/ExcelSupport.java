package com.fourdspace.admin.common.excel;

import cn.idev.excel.ExcelReader;
import cn.idev.excel.ExcelWriter;
import cn.idev.excel.FastExcel;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.read.listener.ReadListener;
import cn.idev.excel.read.metadata.ReadSheet;
import com.fourdspace.admin.common.exception.BusinessException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Excel 导入导出公共支撑：文件校验、流式读取、多工作表写入与下载响应。
 *
 * @author 4dspace
 */
public final class ExcelSupport {

    private ExcelSupport() {
    }

    public static final long MAX_IMPORT_BYTES = 5L * 1024 * 1024;
    public static final int MAX_IMPORT_ROWS = 2000;
    public static final int MAX_EXPORT_ROWS = 10000;
    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String XLSX_EXTENSION = ".xlsx";
    private static final String FORMULA_PREFIXES = "=+-@";
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public record SheetRow<T>(int rowNumber, T data) {
    }

    public record SheetData(String sheetName, Class<?> headClass, List<?> rows) {
    }

    public static byte[] readImportBytes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要导入的 Excel 文件");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw new BusinessException("导入文件不能超过 5MB");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(XLSX_EXTENSION)) {
            throw new BusinessException("仅支持导入 .xlsx 格式的文件");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("读取导入文件失败，请稍后重试");
        }
        if (content.length == 0) {
            throw new BusinessException("请选择要导入的 Excel 文件");
        }
        if (content.length > MAX_IMPORT_BYTES) {
            throw new BusinessException("导入文件不能超过 5MB");
        }
        if (content.length < 4 || content[0] != 'P' || content[1] != 'K'
                || content[2] != 3 || content[3] != 4) {
            throw new BusinessException("文件格式不正确，请上传有效的 .xlsx 文件");
        }
        return content;
    }

    public static List<String> sheetNames(byte[] content) {
        try (InputStream in = new ByteArrayInputStream(content);
             ExcelReader reader = FastExcel.read(in).build()) {
            return reader.excelExecutor().sheetList().stream()
                    .map(ReadSheet::getSheetName)
                    .filter(Objects::nonNull)
                    .toList();
        } catch (Exception e) {
            throw parseError(e);
        }
    }

    public static <T> List<SheetRow<T>> readSheetByIndex(byte[] content, Class<T> headClass,
                                                         int sheetNo, int maxRows) {
        return readRows(content, headClass, sheetNo, null, maxRows);
    }

    public static <T> List<SheetRow<T>> readSheetByName(byte[] content, Class<T> headClass,
                                                        String sheetName, int maxRows) {
        return readRows(content, headClass, null, sheetName, maxRows);
    }

    private static <T> List<SheetRow<T>> readRows(byte[] content, Class<T> headClass,
                                                  Integer sheetNo, String sheetName, int maxRows) {
        List<SheetRow<T>> rows = new ArrayList<>();
        try (InputStream in = new ByteArrayInputStream(content)) {
            ReadListener<T> listener = new ReadListener<>() {
                @Override
                public void invoke(T data, AnalysisContext context) {
                    if (isBlankRow(data)) {
                        return;
                    }
                    if (rows.size() >= maxRows) {
                        throw new BusinessException("单次导入不能超过 " + MAX_IMPORT_ROWS + " 行");
                    }
                    int rowIndex = context.readRowHolder() == null
                            || context.readRowHolder().getRowIndex() == null
                            ? rows.size() + 1
                            : context.readRowHolder().getRowIndex();
                    rows.add(new SheetRow<>(rowIndex + 1, data));
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                }
            };
            var builder = FastExcel.read(in, headClass, listener);
            if (sheetName != null) {
                builder.sheet(sheetName).doRead();
            } else {
                builder.sheet(sheetNo == null ? 0 : sheetNo).doRead();
            }
        } catch (Exception e) {
            throw parseError(e);
        }
        return rows;
    }

    public static byte[] write(List<?> rows, Class<?> headClass, String sheetName) {
        return writeSheets(List.of(new SheetData(sheetName, headClass, rows)));
    }

    public static byte[] writeSheets(List<SheetData> sheets) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ExcelWriter writer = FastExcel.write(out).autoCloseStream(false).build()) {
            for (int i = 0; i < sheets.size(); i++) {
                SheetData sheet = sheets.get(i);
                writer.write(sheet.rows(), FastExcel.writerSheet(i, sheet.sheetName())
                        .head(sheet.headClass())
                        .build());
            }
        } catch (Exception e) {
            throw new BusinessException("生成 Excel 文件失败，请稍后重试");
        }
        return out.toByteArray();
    }

    public static ResponseEntity<byte[]> attachment(byte[] content, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(XLSX_CONTENT_TYPE));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        headers.setContentLength(content.length);
        return new ResponseEntity<>(content, headers, HttpStatus.OK);
    }

    public static String fileName(String prefix, boolean template) {
        String base = template ? prefix + "-template" : prefix;
        return base + "-" + LocalDateTime.now().format(FILE_TIME) + XLSX_EXTENSION;
    }

    /** 防止以 = + - @ 开头的文本被 Excel 当作公式执行 */
    public static String escapeFormula(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        return FORMULA_PREFIXES.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
    }

    /** 状态列兼容 1/0 与“启用/禁用” */
    public static Integer parseStatus(String raw, List<String> errors) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            errors.add("状态不能为空");
            return 0;
        }
        if ("1".equals(value) || "启用".equals(value)) {
            return 1;
        }
        if ("0".equals(value) || "禁用".equals(value)) {
            return 0;
        }
        errors.add("状态取值不正确（可选：启用、禁用）");
        return 0;
    }

    public static Integer parseSortOrder(String raw, List<String> errors) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            errors.add("排序不能为空");
            return 0;
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 0 || parsed > 9999) {
                errors.add("排序必须在 0 到 9999 之间");
                return 0;
            }
            return parsed;
        } catch (NumberFormatException e) {
            errors.add("排序必须为 0 到 9999 之间的整数");
            return 0;
        }
    }

    private static boolean isBlankRow(Object row) {
        if (row == null) {
            return true;
        }
        try {
            for (Field field : row.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                Object value = field.get(row);
                if (value instanceof String text) {
                    if (!text.isBlank()) {
                        return false;
                    }
                } else if (value != null) {
                    return false;
                }
            }
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    private static BusinessException parseError(Throwable throwable) {
        Throwable cursor = throwable;
        for (int depth = 0; cursor != null && depth < 16; depth++, cursor = cursor.getCause()) {
            if (cursor instanceof BusinessException businessException) {
                return businessException;
            }
        }
        return new BusinessException("Excel 文件解析失败，请确认文件为有效的 .xlsx 且使用导入模板");
    }
}
