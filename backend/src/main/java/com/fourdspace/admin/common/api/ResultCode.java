package com.fourdspace.admin.common.api;

import lombok.Getter;

/**
 * 通用状态码枚举。
 *
 * @author 4dspace
 */
@Getter
public enum ResultCode {

    /** 操作成功 */
    SUCCESS(200, "操作成功"),
    /** 操作失败 */
    FAILED(500, "操作失败"),
    /** 参数校验失败 */
    VALIDATE_FAILED(400, "参数校验失败"),
    /** 未登录或 token 已失效 */
    UNAUTHORIZED(401, "未登录或登录已失效"),
    /** 无访问权限 */
    FORBIDDEN(403, "无访问权限"),
    /** 资源不存在 */
    NOT_FOUND(404, "资源不存在");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
