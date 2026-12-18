package com.fourdspace.admin.dto.system.excel;

import java.util.List;

/**
 * Excel 导入结果：校验失败时整批不写入。
 *
 * @author 4dspace
 */
public record ExcelImportResult(int total, int successCount, int failureCount, List<RowError> errors) {

    public static ExcelImportResult success(int total) {
        return new ExcelImportResult(total, total, 0, List.of());
    }

    public static ExcelImportResult failed(int total, List<RowError> errors) {
        return new ExcelImportResult(total, 0, total, List.copyOf(errors));
    }

    public record RowError(int rowNumber, String reason) {
    }
}
