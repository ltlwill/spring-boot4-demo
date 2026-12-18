package com.fourdspace.admin.audit.annotation;

/**
 * 操作日志类型，code 对应 sys_oper_log.oper_type。
 *
 * @author 4dspace
 */
public enum OperType {
    CREATE(1),
    UPDATE(2),
    DELETE(3),
    GRANT(4),
    EXPORT(5),
    OTHER(6),
    IMPORT(7);

    private final int code;

    OperType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
