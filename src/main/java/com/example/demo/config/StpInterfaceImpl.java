package com.example.demo.config;

import cn.dev33.satoken.stp.StpInterface;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Sa-Token 权限数据源实现。
 *
 * <p>Sa-Token 在执行 {@code @SaCheckPermission} / {@code @SaCheckRole} 等注解鉴权时，
 * 会回调本类返回的权限码与角色码集合。生产环境中应改为从数据库/缓存中根据
 * {@code loginId} 查询真实的权限与角色，此处仅返回演示数据。</p>
 *
 * @author example
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    /**
     * 返回指定账号拥有的权限码集合。
     *
     * @param loginId   登录账号 id
     * @param loginType 账号类型
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        // TODO 实际项目中应根据 loginId 从数据库或缓存加载真实权限
        List<String> list = new ArrayList<>();
        list.add("user:list");
        list.add("user:add");
        list.add("user:update");
        list.add("user:delete");
        return list;
    }

    /**
     * 返回指定账号拥有的角色码集合。
     *
     * @param loginId   登录账号 id
     * @param loginType 账号类型
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        // TODO 实际项目中应根据 loginId 从数据库或缓存加载真实角色
        List<String> list = new ArrayList<>();
        list.add("admin");
        return list;
    }
}
