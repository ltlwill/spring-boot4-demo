package com.fourdspace.admin.service.system.log;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.audit.AuditCsvExporter;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.log.LoginLogQuery;
import com.fourdspace.admin.entity.system.log.SysLoginLog;
import com.fourdspace.admin.mapper.system.log.SysLoginLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysLoginLogService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int EXPORT_LIMIT = 5000;

    private final SysLoginLogMapper loginLogMapper;

    public IPage<SysLoginLog> page(LoginLogQuery query) {
        validatePaging(query);
        validateFilters(query);
        return loginLogMapper.selectPage(new Page<>(query.getCurrent(), query.getSize()), wrapper(query));
    }

    public SysLoginLog detail(long id) {
        SysLoginLog log = loginLogMapper.selectById(id);
        if (log == null) {
            throw new BusinessException("登录日志不存在");
        }
        return log;
    }

    public boolean delete(long id) {
        if (loginLogMapper.deleteById(id) != 1) {
            throw new BusinessException("登录日志不存在");
        }
        return true;
    }

    public int clean(LoginLogQuery query) {
        validateFilters(query);
        LambdaQueryWrapper<SysLoginLog> wrapper = filterWrapper(query);
        wrapper.gt(SysLoginLog::getId, 0);
        return loginLogMapper.delete(wrapper);
    }

    public int cleanBefore(LocalDateTime before) {
        return loginLogMapper.delete(Wrappers.<SysLoginLog>lambdaQuery()
                .gt(SysLoginLog::getId, 0)
                .lt(SysLoginLog::getLoginTime, before));
    }

    public byte[] exportCsv(LoginLogQuery query) {
        validateFilters(query);
        List<SysLoginLog> logs = loginLogMapper.selectList(wrapper(query).last("LIMIT " + EXPORT_LIMIT));
        List<List<String>> rows = new ArrayList<>(logs.size());
        for (SysLoginLog log : logs) {
            rows.add(List.of(
                    format(log.getLoginTime()),
                    nullToEmpty(log.getUsername()),
                    Integer.valueOf(2).equals(log.getEventType()) ? "退出" : "登录",
                    authTypeLabel(log.getAuthType()),
                    Integer.valueOf(1).equals(log.getStatus()) ? "成功" : "失败",
                    nullToEmpty(log.getMessage()),
                    nullToEmpty(log.getClientIp()),
                    nullToEmpty(log.getUserAgent())
            ));
        }
        return AuditCsvExporter.toCsv(List.of(
                "时间", "账号", "事件类型", "认证方式", "状态", "说明", "客户端IP", "User-Agent"), rows);
    }

    private LambdaQueryWrapper<SysLoginLog> wrapper(LoginLogQuery query) {
        return filterWrapper(query)
                .orderByDesc(SysLoginLog::getLoginTime)
                .orderByDesc(SysLoginLog::getId);
    }

    private LambdaQueryWrapper<SysLoginLog> filterWrapper(LoginLogQuery query) {
        String username = StrUtil.trimToNull(query.getUsername());
        LocalDateTime start = parseTime(query.getStartTime(), "开始时间");
        LocalDateTime end = parseTime(query.getEndTime(), "结束时间");
        if (start != null && end != null && start.isAfter(end)) {
            throw new BusinessException("开始时间不能晚于结束时间");
        }
        return Wrappers.<SysLoginLog>lambdaQuery()
                .like(username != null, SysLoginLog::getUsername, username)
                .eq(query.getEventType() != null, SysLoginLog::getEventType, query.getEventType())
                .eq(query.getAuthType() != null, SysLoginLog::getAuthType, query.getAuthType())
                .eq(query.getStatus() != null, SysLoginLog::getStatus, query.getStatus())
                .ge(start != null, SysLoginLog::getLoginTime, start)
                .le(end != null, SysLoginLog::getLoginTime, end);
    }

    private void validatePaging(LoginLogQuery query) {
        if (query == null || query.getCurrent() < 1 || query.getSize() < 1 || query.getSize() > 100) {
            throw new BusinessException("分页参数不正确");
        }
    }

    private void validateFilters(LoginLogQuery query) {
        if (query == null) {
            throw new BusinessException("查询参数不正确");
        }
        if (query.getEventType() != null && query.getEventType() != 1 && query.getEventType() != 2) {
            throw new BusinessException("事件类型参数不正确");
        }
        if (query.getAuthType() != null && (query.getAuthType() < 1 || query.getAuthType() > 3)) {
            throw new BusinessException("认证方式参数不正确");
        }
        if (query.getStatus() != null && query.getStatus() != 0 && query.getStatus() != 1) {
            throw new BusinessException("状态参数不正确");
        }
    }

    private LocalDateTime parseTime(String value, String label) {
        String text = StrUtil.trimToNull(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(text, DATE_TIME);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (DateTimeParseException e) {
                throw new BusinessException(label + "格式不正确");
            }
        }
    }

    private String format(LocalDateTime time) {
        return time == null ? "" : DATE_TIME.format(time);
    }

    private String authTypeLabel(Integer type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case 1 -> "账号密码";
            case 2 -> "企业微信";
            case 3 -> "会话";
            default -> "其他";
        };
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
