package com.fourdspace.admin.dto.system.log;

import lombok.Data;

@Data
public class OperLogQuery {
    private long current = 1;
    private long size = 10;
    private String username;
    private String module;
    private Integer operType;
    private Integer status;
    private String startTime;
    private String endTime;
}
