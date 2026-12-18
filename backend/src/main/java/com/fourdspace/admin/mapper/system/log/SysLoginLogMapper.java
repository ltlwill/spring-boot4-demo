package com.fourdspace.admin.mapper.system.log;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.system.log.SysLoginLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysLoginLogMapper extends BaseMapper<SysLoginLog> {
}
