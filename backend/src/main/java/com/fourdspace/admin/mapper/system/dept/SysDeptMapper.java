package com.fourdspace.admin.mapper.system.dept;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fourdspace.admin.entity.system.dept.SysDept;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 系统部门 Mapper。
 *
 * @author 4dspace
 */
@Mapper
public interface SysDeptMapper extends BaseMapper<SysDept> {

    /**
     * 批量替换子树节点的祖级路径前缀。
     *
     * @param oldPrefix 旧的自身及上级前缀，如 0,1,
     * @param newPrefix 新的自身及上级前缀，如 0,5,1,
     * @param offset    SUBSTRING 起始位置（1 开始），旧前缀长度 + 1
     * @return 更新行数
     */
    int updateSubtreeAncestors(@Param("oldPrefix") String oldPrefix,
                               @Param("newPrefix") String newPrefix,
                               @Param("offset") int offset);
}
