package com.fourdspace.admin;

import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.common.util.CronUtils;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CronUtilsTest {
    @Test
    void normalizesWhitespaceFiveFieldsAndMacros() {
        assertThat(CronUtils.normalize("  */5   * * * * *  ")).isEqualTo("*/5 * * * * *");
        assertThat(CronUtils.normalize("*/5 * * * *")).isEqualTo("0 */5 * * * *");
        assertThat(CronUtils.normalize("@daily")).isEqualTo("0 0 0 * * *");
        assertThat(CronUtils.normalize("@HOURLY")).isEqualTo("0 0 * * * *");
        assertThat(CronUtils.normalize("0 0 12 * * ?")).isEqualTo("0 0 12 * * ?");
    }

    @Test
    void computesNextRunTimeAfterBase() {
        LocalDateTime base = LocalDateTime.of(2026, 12, 14, 10, 0, 30);
        assertThat(CronUtils.next("0 * * * * *", base)).isEqualTo(LocalDateTime.of(2026, 12, 14, 10, 1, 0));
        assertThat(CronUtils.next("0 30 2 * * *", base)).isEqualTo(LocalDateTime.of(2026, 12, 15, 2, 30, 0));
    }

    @Test
    void rejectsMalformedExpressions() {
        assertThatThrownBy(() -> CronUtils.normalize(""))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> CronUtils.normalize("0 0 * * * * *"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> CronUtils.normalize("not a cron"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> CronUtils.normalize("0 61 * * * *"))
                .isInstanceOf(BusinessException.class);
    }
}
