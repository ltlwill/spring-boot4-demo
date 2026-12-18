package com.fourdspace.admin.entity.system.dept;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 系统部门实体。
 *
 * @author 4dspace
 */
@Data
@TableName("sys_dept")
@Schema(description = "系统部门")
public class SysDept implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "上级部门 ID，0 表示根部门")
    private Long parentId;

    @Schema(description = "部门编码")
    private String deptCode;

    @Schema(description = "部门名称")
    private String deptName;

    @Schema(description = "部门英文名称")
    private String deptNameEn;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "祖级路径，如 0,1,3,")
    private String ancestors;

    @Schema(description = "乐观锁版本号")
    @Version
    private Integer version;

    @Schema(description = "逻辑删除标记：未删除为 0，删除后为自身 ID")
    @TableLogic(value = "0", delval = "id")
    @TableField(select = false)
    private Long deleted;

    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private List<SysDept> children;
}
