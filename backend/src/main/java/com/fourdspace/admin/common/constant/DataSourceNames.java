package com.fourdspace.admin.common.constant;

/**
 * dynamic-datasource 数据源名称常量，与配置文件中
 * {@code spring.datasource.dynamic.datasource} 下的节点名一一对应。
 *
 * @author 4dspace
 */
public final class DataSourceNames {

    public static final String MASTER = "master";

    public static final String SLAVE = "slave";

    private DataSourceNames() {
    }
}
