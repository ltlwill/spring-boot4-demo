package com.fourdspace.admin.entity.system.user;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 系统用户实体（演示用）。
 *
 * @author 4dspace
 */
@Data
@TableName("sys_user")
@Schema(description = "系统用户")
public class SysUser implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "性别：0-未知，1-男，2-女")
    private Integer gender;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "密码（加密存储，序列化时忽略，禁止返回给前端）")
    @JsonIgnore
    private String password;

    @Schema(description = "绑定的企业微信成员 UserId")
    @JsonIgnore
    private String wecomUserId;

    @Schema(description = "所属部门 ID")
    private Long deptId;

    @Schema(description = "所属部门名称")
    @TableField(exist = false)
    private String deptName;

    @Schema(description = "所属部门英文名称")
    @TableField(exist = false)
    private String deptNameEn;

    @Schema(description = "所属部门编码")
    @TableField(exist = false)
    private String deptCode;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "乐观锁版本号")
    @Version
    private Integer version;

    @Schema(description = "逻辑删除标记：0-未删除，1-已删除")
    @TableLogic
    @TableField(select = false)
    private Integer deleted;

    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
