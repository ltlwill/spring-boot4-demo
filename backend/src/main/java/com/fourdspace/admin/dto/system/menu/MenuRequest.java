package com.fourdspace.admin.dto.system.menu;

import jakarta.validation.constraints.*;

public record MenuRequest(
        @Positive Long id,
        @NotNull(message = "上级菜单不能为空") @Min(value = 0, message = "上级菜单不正确") Long parentId,
        @NotBlank(message = "菜单名称不能为空") @Size(max = 64, message = "菜单名称不能超过64个字符") String menuName,
        @Size(max = 64, message = "英文名称不能超过64个字符") String menuNameEn,
        @Size(max = 64, message = "国际化键不能超过64个字符") String i18nKey,
        @NotNull(message = "请选择菜单类型") @Min(value = 1, message = "菜单类型不正确")
        @Max(value = 4, message = "菜单类型不正确") Integer menuType,
        @Size(max = 128, message = "路由路径不能超过128个字符") String routePath,
        @Size(max = 64, message = "权限码不能超过64个字符") String permission,
        @Size(max = 32, message = "图标标识不能超过32个字符") String icon,
        @NotNull(message = "排序不能为空") @Min(value = 0, message = "排序不能小于0")
        @Max(value = 9999, message = "排序不能大于9999") Integer sortOrder,
        @NotNull(message = "请选择是否显示") @Min(0) @Max(1) Integer visible,
        @NotNull(message = "请选择状态") @Min(0) @Max(1) Integer status,
        @Min(value = 0, message = "访问方式不正确") @Max(value = 1, message = "访问方式不正确") Integer isPublic
) {}
