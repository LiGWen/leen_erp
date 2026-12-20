package com.leen.erp.security;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 预置角色与权限矩阵。权限码同时用于后端 @PreAuthorize 与前端菜单/按钮控制。
 */
public enum Role {
    ADMIN("系统管理员", List.of("*")),
    SALES("销售专员", List.of("dashboard:view", "master:view", "sales:view", "sales:manage", "inventory:view", "ai:use")),
    PURCHASE("采购专员", List.of("dashboard:view", "master:view", "purchase:view", "purchase:manage", "inventory:view", "ai:use")),
    WAREHOUSE("仓储主管", List.of("dashboard:view", "master:view", "inventory:view", "inventory:manage", "ai:use")),
    FINANCE("财务主管", List.of("dashboard:view", "master:view", "finance:view", "finance:manage", "sales:view", "purchase:view", "ai:use")),
    PRODUCTION("生产计划员", List.of("dashboard:view", "master:view", "production:view", "production:manage", "inventory:view", "ai:use")),
    VIEWER("管理层只读", List.of("dashboard:view", "master:view", "sales:view", "purchase:view", "inventory:view", "production:view", "finance:view", "ai:use"));

    public static final List<String> ALL_PERMISSIONS = List.of(
            "dashboard:view", "master:view", "master:manage", "sales:view", "sales:manage", "purchase:view", "purchase:manage",
            "inventory:view", "inventory:manage", "production:view", "production:manage", "finance:view", "finance:manage",
            "ai:use", "system:manage"
    );

    private final String label;
    private final List<String> permissions;

    Role(String label, List<String> permissions) {
        this.label = label;
        this.permissions = permissions;
    }

    public String getLabel() {
        return label;
    }

    public List<String> getPermissions() {
        return permissions.contains("*") ? ALL_PERMISSIONS : permissions;
    }

    public static Role of(String code) {
        try {
            return Role.valueOf(code);
        } catch (Exception ex) {
            return VIEWER;
        }
    }
}
