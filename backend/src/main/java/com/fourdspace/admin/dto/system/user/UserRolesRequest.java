package com.fourdspace.admin.dto.system.user;

import jakarta.validation.constraints.*;
import java.util.List;

public record UserRolesRequest(
        @NotNull @Size(max = 100) List<@NotNull @Positive Long> roleIds,
        @NotNull(message = "版本不能为空，请刷新后重试") @Min(0) Integer version
) {}
