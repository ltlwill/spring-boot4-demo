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
import com.fourdspace.admin.dto.system.log.OperLogQuery;
import com.fourdspace.admin.entity.system.log.SysOperLog;
import com.fourdspace.admin.mapper.system.log.SysOperLogMapper;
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
public class SysOperLogService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int EXPORT_LIMIT = 5000;

    private final SysOperLogMapper operLogMapper;

    public IPage<SysOperLog> page(OperLogQuery query) {
        validatePaging(query);
        validateFilters(query);
        return operLogMapper.selectPage(new Page<>(query.getCurrent(), query.getSize()), wrapper(query));
    }

    public SysOperLog detail(long id) {
        SysOperLog log = operLogMapper.selectById(id);
        if (log == null) {
            throw new BusinessException("操作日志不存在");
        }
        return log;
    }

    public boolean delete(long id) {
        if (operLogMapper.deleteById(id) != 1) {
            throw new BusinessException("操作日志不存在");
        }
        return true;
    }

    public int clean(OperLogQuery query) {
        validateFilters(query);
        LambdaQueryWrapper<SysOperLog> wrapper = filterWrapper(query);
        wrapper.gt(SysOperLog::getId, 0);
        return operLogMapper.delete(wrapper);
    }

    public int cleanBefore(LocalDateTime before) {
        return operLogMapper.delete(Wrappers.<SysOperLog>lambdaQuery()
                .gt(SysOperLog::getId, 0)
                .lt(SysOperLog::getOperTime, before));
    }

    public byte[] exportCsv(OperLogQuery query) {
        validateFilters(query);
        List<SysOperLog> logs = operLogMapper.selectList(wrapper(query).last("LIMIT " + EXPORT_LIMIT));
        List<List<String>> rows = new ArrayList<>(logs.size());
        for (SysOperLog log : logs) {
            rows.add(List.of(
                    format(log.getOperTime()),
                    nullToEmpty(log.getUsername()),
                    nullToEmpty(log.getModule()),
                    nullToEmpty(log.getAction()),
                    operTypeLabel(log.getOperType()),
                    nullToEmpty(log.getRequestMethod()),
                    nullToEmpty(log.getRequestUrl()),
                    Integer.valueOf(1).equals(log.getStatus()) ? "成功" : "失败",
                    nullToEmpty(log.getResponseMessage()),
                    nullToEmpty(log.getErrorMessage()),
                    nullToEmpty(log.getClientIp()),
                    log.getDurationMs() == null ? "" : String.valueOf(log.getDurationMs()),
                    nullToEmpty(log.getRequestParams()),
                    nullToEmpty(log.getUserAgent())
            ));
        }
        return AuditCsvExporter.toCsv(List.of(
                "操作时间", "账号", "模块", "操作", "操作类型", "请求方式", "请求地址", "状态",
                "结果说明", "错误信息", "客户端IP", "耗时(ms)", "请求参数", "User-Agent"), rows);
    }

    private LambdaQueryWrapper<SysOperLog> wrapper(OperLogQuery query) {
        return filterWrapper(query)
                .orderByDesc(SysOperLog::getOperTime)
                .orderByDesc(SysOperLog::getId);
    }

    private LambdaQueryWrapper<SysOperLog> filterWrapper(OperLogQuery query) {
        String username = StrUtil.trimToNull(query.getUsername());
        String module = StrUtil.trimToNull(query.getModule());
        LocalDateTime start = parseTime(query.getStartTime(), "开始时间");
        LocalDateTime end = parseTime(query.getEndTime(), "结束时间");
        if (start != null && end != null && start.isAfter(end)) {
            throw new BusinessException("开始时间不能晚于结束时间");
        }
        return Wrappers.<SysOperLog>lambdaQuery()
                .like(username != null, SysOperLog::getUsername, username)
                .like(module != null, SysOperLog::getModule, module)
                .eq(query.getOperType() != null, SysOperLog::getOperType, query.getOperType())
                .eq(query.getStatus() != null, SysOperLog::getStatus, query.getStatus())
                .ge(start != null, SysOperLog::getOperTime, start)
                .le(end != null, SysOperLog::getOperTime, end);
    }

    private void validatePaging(OperLogQuery query) {
        if (query == null || query.getCurrent() < 1 || query.getSize() < 1 || query.getSize() > 100) {
            throw new BusinessException("分页参数不正确");
        }
    }

    private void validateFilters(OperLogQuery query) {
        if (query == null) {
            throw new BusinessException("查询参数不正确");
        }
        if (query.getOperType() != null && (query.getOperType() < 1 || query.getOperType() > 6)) {
            throw new BusinessException("操作类型参数不正确");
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

    private String operTypeLabel(Integer type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case 1 -> "新增";
            case 2 -> "修改";
            case 3 -> "删除";
            case 4 -> "授权";
            case 5 -> "导出";
            default -> "其他";
        };
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
