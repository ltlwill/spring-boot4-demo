package com.fourdspace.admin.entity.ai;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 会话消息。
 *
 * @author 4dspace
 */
@Data
@TableName("ai_message")
@Schema(description = "AI 会话消息")
public class AiMessage implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "所属会话 ID")
    private Long conversationId;

    @Schema(description = "角色：user / assistant / system")
    private String role;

    @Schema(description = "消息内容")
    private String content;

    @Schema(description = "生成该消息的模型编码快照")
    private String modelCode;

    @Schema(description = "输入 token 数")
    private Integer promptTokens;

    @Schema(description = "输出 token 数")
    private Integer completionTokens;

    @Schema(description = "生成耗时（毫秒）")
    private Integer latencyMs;

    @Schema(description = "状态：success / error / interrupted")
    private String status;

    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
