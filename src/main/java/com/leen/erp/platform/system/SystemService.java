package com.leen.erp.platform.system;

import com.leen.erp.common.BizException;
import com.leen.erp.platform.audit.AuditService;
import com.leen.erp.security.Role;
import com.leen.erp.security.UserAccount;
import com.leen.erp.security.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SystemService {
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<UserView> listUsers() {
        return userRepository.findAllByOrderByIdAsc().stream().map(this::toView).toList();
    }

    @Transactional
    public UserView createUser(SystemController.CreateUserRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw BizException.conflict("用户名已存在");
        }
        Role role = Role.of(request.role());
        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setDisplayName(request.displayName().trim());
        user.setRoleCode(role.name());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEmail(request.email());
        user.setPhone(request.phone());
        user.setDepartment(request.department());
        user.setEnabled(true);
        userRepository.save(user);
        auditService.log("用户与权限", "CREATE_USER", "USER", user.getId(), "新增用户 " + user.getDisplayName() + "（" + role.getLabel() + "）");
        return toView(user);
    }

    @Transactional
    public UserView toggleUser(Long id, boolean enabled) {
        UserAccount user = userRepository.findById(id).orElseThrow(() -> BizException.notFound("用户不存在"));
        if (user.getId().equals(1L) && !enabled) {
            throw new BizException("内置超级管理员不可停用");
        }
        user.setEnabled(enabled);
        userRepository.save(user);
        auditService.log("用户与权限", enabled ? "ENABLE_USER" : "DISABLE_USER", "USER", id, "将用户 " + user.getDisplayName() + " 设为" + (enabled ? "启用" : "停用"));
        return toView(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        if (newPassword == null || newPassword.length() < 6) {
            throw new BizException("新密码至少 6 位");
        }
        UserAccount user = userRepository.findById(id).orElseThrow(() -> BizException.notFound("用户不存在"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        auditService.log("用户与权限", "RESET_PASSWORD", "USER", id, "重置用户 " + user.getDisplayName() + " 的密码");
    }

    private UserView toView(UserAccount user) {
        Role role = Role.of(user.getRoleCode());
        return new UserView(user.getId(), user.getUsername(), user.getDisplayName(), role.name(), role.getLabel(),
                user.getDepartment(), user.getEmail(), user.getPhone(), user.isEnabled(), user.getLastLoginAt(), user.getCreatedAt());
    }

    public record UserView(Long id, String username, String displayName, String role, String roleName,
                           String department, String email, String phone, boolean enabled,
                           java.time.LocalDateTime lastLoginAt, java.time.LocalDateTime createdAt) {
    }
}
