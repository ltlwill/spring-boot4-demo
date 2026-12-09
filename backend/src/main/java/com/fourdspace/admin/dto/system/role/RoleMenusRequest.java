package com.fourdspace.admin.dto.system.role;

import jakarta.validation.constraints.*;

import java.util.List;

public record RoleMenusRequest(
        @NotNull @Size(max = 500) List<@NotNull @Positive Long> menuIds,
        @NotNull(message = "版本不能为空，请刷新后重试") @Min(0) Integer version
) {}
