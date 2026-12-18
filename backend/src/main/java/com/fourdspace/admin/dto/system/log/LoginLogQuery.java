package com.fourdspace.admin.dto.system.log;

import lombok.Data;

@Data
public class LoginLogQuery {
    private long current = 1;
    private long size = 10;
    private String username;
    private Integer eventType;
    private Integer authType;
    private Integer status;
    private String startTime;
    private String endTime;
}
