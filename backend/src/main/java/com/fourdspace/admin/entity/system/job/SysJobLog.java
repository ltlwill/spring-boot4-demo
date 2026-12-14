package com.fourdspace.admin.entity.system.job;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_job_log")
public class SysJobLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long jobId;
    private String jobName;
    private String handlerKey;
    private Integer status;
    private String message;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationMs;
}
