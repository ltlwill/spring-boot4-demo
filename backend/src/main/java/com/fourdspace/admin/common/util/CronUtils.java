package com.fourdspace.admin.common.util;

import com.fourdspace.admin.common.exception.BusinessException;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Cron 表达式工具：统一为 Spring 6 段格式（秒 分 时 日 月 周），并兼容 5 段与常用宏。
 */
public final class CronUtils {
    private static final Pattern BLANKS = Pattern.compile("\\s+");
    private static final Map<String, String> MACROS = Map.of(
            "@yearly", "0 0 0 1 1 *",
            "@annually", "0 0 0 1 1 *",
            "@monthly", "0 0 0 1 * *",
            "@weekly", "0 0 0 * * 0",
            "@daily", "0 0 0 * * *",
            "@midnight", "0 0 0 * * *",
            "@hourly", "0 0 * * * *"
    );

    private CronUtils() {
    }

    public static String normalize(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new BusinessException("Cron 表达式不能为空");
        }
        String raw = BLANKS.matcher(expression.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
        String normalized = BLANKS.matcher(MACROS.getOrDefault(raw, raw)).replaceAll(" ");
        int fields = normalized.split(" ").length;
        if (fields == 5) {
            normalized = "0 " + normalized;
        } else if (fields != 6) {
            throw new BusinessException("Cron 表达式须为 6 段（秒 分 时 日 月 周）");
        }
        parse(normalized);
        return normalized;
    }

    public static CronExpression parse(String expression) {
        try {
            return CronExpression.parse(expression);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Cron 表达式不正确：" + e.getMessage());
        }
    }

    public static LocalDateTime next(String expression, LocalDateTime base) {
        CronExpression cron = parse(expression);
        return cron.next(base);
    }
}
