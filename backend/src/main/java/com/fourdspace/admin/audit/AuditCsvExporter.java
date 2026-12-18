package com.fourdspace.admin.audit;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 简易 CSV 导出：UTF-8 BOM、双引号转义，并处理单元格公式注入。
 *
 * @author 4dspace
 */
public final class AuditCsvExporter {

    private AuditCsvExporter() {
    }

    public static byte[] toCsv(List<String> headers, List<List<String>> rows) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        appendRow(builder, headers);
        for (List<String> row : rows) {
            appendRow(builder, row);
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendRow(StringBuilder builder, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(cell(cells.get(i)));
        }
        builder.append("\r\n");
    }

    private static String cell(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
