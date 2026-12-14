package com.rishabh.eventhub.controller;

import com.rishabh.eventhub.dto.PageResponse;
import com.rishabh.eventhub.dto.UpdateRoleRequest;
import com.rishabh.eventhub.dto.UserResponse;
import com.rishabh.eventhub.service.UserAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserAdminService userAdminService;

    @GetMapping
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return userAdminService.list(page, size);
    }

    @PatchMapping("/{id}/role")
    public UserResponse changeRole(@PathVariable Long id,
                                   @Valid @RequestBody UpdateRoleRequest request,
                                   Authentication authentication) {
        return userAdminService.changeRole(authentication.getName(), id, request.role());
    }
}