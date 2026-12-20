package com.leen.erp.security;

import com.leen.erp.common.BizException;
import com.leen.erp.platform.audit.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    @Transactional
    public AuthController.LoginResponse login(AuthController.LoginRequest request) {
        UserAccount user = userRepository.findByUsername(request.username().trim())
                .orElseThrow(() -> new BizException(401, HttpStatus.UNAUTHORIZED, "用户名或密码错误"));
        if (!user.isEnabled()) {
            throw new BizException(403, HttpStatus.FORBIDDEN, "该账号已停用，请联系管理员");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BizException(401, HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);
        auditService.log("认证中心", "LOGIN", "USER", user.getId(), user.getDisplayName() + " 登录系统");
        String token = jwtService.generate(user);
        return new AuthController.LoginResponse(token, jwtService.getExpireSeconds(), toInfo(user));
    }

    @Transactional(readOnly = true)
    public AuthController.UserInfo currentUser(String username) {
        UserAccount user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BizException(401, HttpStatus.UNAUTHORIZED, "账号不存在"));
        return toInfo(user);
    }

    public AuthController.UserInfo toInfo(UserAccount user) {
        Role role = Role.of(user.getRoleCode());
        return new AuthController.UserInfo(user.getId(), user.getUsername(), user.getDisplayName(), role.name(),
                role.getLabel(), user.getDepartment(), user.getEmail(), role.getPermissions());
    }

    public List<RoleOption> roles() {
        return java.util.Arrays.stream(Role.values()).map(r -> new RoleOption(r.name(), r.getLabel(), r.getPermissions())).toList();
    }

    public record RoleOption(String code, String label, List<String> permissions) {
    }
}
