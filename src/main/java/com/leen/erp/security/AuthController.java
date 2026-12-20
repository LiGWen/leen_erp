package com.leen.erp.security;

import com.leen.erp.common.ApiResponse;
import com.leen.erp.common.BizException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ApiResponse<UserInfo> me(Authentication authentication) {
        if (authentication == null) {
            throw new BizException(401, HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return ApiResponse.ok(authService.currentUser(authentication.getName()));
    }

    public record LoginRequest(@NotBlank(message = "请输入用户名") String username,
                               @NotBlank(message = "请输入密码") String password) {
    }

    public record LoginResponse(String token, long expiresIn, UserInfo user) {
    }

    public record UserInfo(Long id, String username, String displayName, String role, String roleName,
                           String department, String email, List<String> permissions) {
    }
}
