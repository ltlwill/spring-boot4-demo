package com.fourdspace.admin.entity.system.role;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_role")
public class SysRole {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String roleName;
    private String roleNameEn;
    private String roleCode;
    private Integer status;
    private Integer sortOrder;
    private String remark;
    @Version
    private Integer version;
    @TableLogic(value = "0", delval = "id")
    @TableField(select = false)
    private Long deleted;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
