package com.rishabh.eventhub.dto;

import com.rishabh.eventhub.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(
        @NotNull(message = "Role is required")
        Role role
) {}