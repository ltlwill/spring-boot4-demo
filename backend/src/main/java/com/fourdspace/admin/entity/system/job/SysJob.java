package com.fourdspace.admin.entity.system.job;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_job")
public class SysJob {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String jobName;
    private String handlerKey;
    private String cronExpression;
    private String jobParams;
    private Integer status;
    private String remark;
    private LocalDateTime lastRunTime;
    private Integer lastRunStatus;
    private String lastRunMessage;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
    /** 下次计划执行时间，仅列表展示，不落库 */
    @TableField(exist = false)
    private LocalDateTime nextRunTime;
}
