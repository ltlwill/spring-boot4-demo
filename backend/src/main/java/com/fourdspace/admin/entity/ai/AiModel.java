package com.fourdspace.admin.entity.ai;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 模型。
 *
 * @author 4dspace
 */
@Data
@TableName("ai_model")
@Schema(description = "AI 模型")
public class AiModel implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "所属供应商 ID")
    private Long providerId;

    @Schema(description = "模型编码，如 gpt-4o-mini")
    private String modelCode;

    @Schema(description = "展示名称")
    private String displayName;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer enabled;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "逻辑删除标记：0-未删除，删除后为自身 ID")
    @TableLogic(value = "0", delval = "id")
    @TableField(select = false)
    private Long deleted;

    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
