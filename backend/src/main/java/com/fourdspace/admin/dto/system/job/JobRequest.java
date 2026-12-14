package com.fourdspace.admin.dto.system.job;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record JobRequest(
        @Positive Long id,
        @NotBlank(message = "任务名称不能为空") @Size(max = 64, message = "任务名称不能超过64个字符") String jobName,
        @NotBlank(message = "请选择执行器") @Size(max = 64, message = "执行器标识不能超过64个字符") String handlerKey,
        @NotBlank(message = "Cron 表达式不能为空") @Size(max = 128, message = "Cron 表达式不能超过128个字符") String cronExpression,
        @Size(max = 4000, message = "任务参数不能超过4000个字符") String jobParams,
        @NotNull(message = "请选择任务状态") @Min(0) @Max(1) Integer status,
        @Size(max = 255, message = "备注不能超过255个字符") String remark
) {
}
