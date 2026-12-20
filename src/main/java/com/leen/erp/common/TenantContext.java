package com.leen.erp.common;

/**
 * 当前请求的租户上下文。JWT 过滤器在请求进入时写入，在请求结束时清理。
 */
public final class TenantContext {
    public static final String DEFAULT_TENANT = "leen";
    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setTenantId(String tenantId) {
        HOLDER.set(tenantId == null || tenantId.isBlank() ? DEFAULT_TENANT : tenantId.trim());
    }

    public static String getTenantId() {
        String tenantId = HOLDER.get();
        return tenantId == null || tenantId.isBlank() ? DEFAULT_TENANT : tenantId;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
