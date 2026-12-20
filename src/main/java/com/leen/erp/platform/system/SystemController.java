package com.leen.erp.platform.system;

import com.leen.erp.security.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('system:manage')")
public class SystemController {
    private final SystemService systemService;
    private final AuthService authService;

    @GetMapping("/users")
    public List<SystemService.UserView> users() {
        return systemService.listUsers();
    }

    @PostMapping("/users")
    public SystemService.UserView createUser(@Valid @RequestBody CreateUserRequest request) {
        return systemService.createUser(request);
    }

    @PutMapping("/users/{id}/status")
    public SystemService.UserView toggleUser(@PathVariable Long id, @RequestBody StatusRequest request) {
        return systemService.toggleUser(id, request.enabled());
    }

    @PutMapping("/users/{id}/password")
    public void resetPassword(@PathVariable Long id, @Valid @RequestBody PasswordRequest request) {
        systemService.resetPassword(id, request.password());
    }

    @GetMapping("/roles")
    public List<AuthService.RoleOption> roles() {
        return authService.roles();
    }

    public record CreateUserRequest(@NotBlank(message = "请输入用户名") String username,
                                    @NotBlank(message = "请输入姓名") String displayName,
                                    @NotBlank(message = "请选择角色") String role,
                                    @NotBlank(message = "请输入初始密码") @Size(min = 6, message = "密码至少 6 位") String password,
                                    String department, String email, String phone) {
    }

    public record StatusRequest(boolean enabled) {
    }

    public record PasswordRequest(@NotBlank @Size(min = 6, message = "密码至少 6 位") String password) {
    }
}
