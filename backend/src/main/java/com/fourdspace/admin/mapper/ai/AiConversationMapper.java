package com.fourdspace.admin.mapper.ai;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.ai.AiConversation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface AiConversationMapper extends BaseMapper<AiConversation> {

    List<AiConversation> selectOwnersByIds(@Param("ids") Collection<Long> ids);
}
