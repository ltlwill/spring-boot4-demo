package com.fourdspace.admin.entity.ai;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 模型供应商（OpenAI 兼容接口）。
 *
 * @author 4dspace
 */
@Data
@TableName("ai_provider")
@Schema(description = "AI 模型供应商")
public class AiProvider implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "供应商编码")
    private String providerCode;

    @Schema(description = "供应商名称")
    private String providerName;

    @Schema(description = "供应商 Logo 地址")
    private String logoUrl;

    @Schema(description = "OpenAI 兼容接口基础地址")
    private String baseUrl;

    @Schema(description = "API Key 密文（禁止返回给前端）")
    @JsonIgnore
    private String apiKeyCipher;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer enabled;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "备注")
    private String remark;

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
