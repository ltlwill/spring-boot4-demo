package com.fourdspace.admin.entity.system.log;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作日志。
 *
 * @author 4dspace
 */
@Data
@TableName("sys_oper_log")
public class SysOperLog implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String username;
    private String module;
    private String action;
    private Integer operType;
    private String method;
    private String requestMethod;
    private String requestUrl;
    private String requestParams;
    private Integer status;
    private String responseMessage;
    private String errorMessage;
    private String clientIp;
    private String userAgent;
    private Long durationMs;
    private LocalDateTime operTime;
}
