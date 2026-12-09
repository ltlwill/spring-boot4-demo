package com.fourdspace.admin.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 *
 * <p>注册分页、乐观锁、防全表更新删除等插件。分页插件不指定 {@link DbType}，
 * 由框架根据当前数据源连接自动识别数据库类型，从而兼容多数据源下的
 * MySQL / PostgreSQL / SQL Server / Oracle 等不同数据库。</p>
 *
 * @author 4dspace
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // 分页插件（不指定 DbType，自动适配多数据源的不同数据库）
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor();
        // 单页最大条数限制，-1 表示不限制
        pagination.setMaxLimit(500L);
        // 页码超出最大页时返回空数据而非跳到首页
        pagination.setOverflow(false);
        interceptor.addInnerInterceptor(pagination);

        // 乐观锁插件（配合实体 @Version 字段）
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());

        // 攻击 SQL 阻断插件：阻止恶意的全表更新与删除
        interceptor.addInnerInterceptor(new BlockAttackInnerInterceptor());

        return interceptor;
    }
}
