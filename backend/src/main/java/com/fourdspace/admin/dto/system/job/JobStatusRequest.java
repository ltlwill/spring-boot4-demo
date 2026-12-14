package com.fourdspace.admin.dto.system.job;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record JobStatusRequest(
        @NotNull(message = "请选择任务状态") @Min(0) @Max(1) Integer status
) {
}
