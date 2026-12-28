package com.xiaole.workbench.common;

/**
 * 统一响应封装，供全局异常处理与后续模块通用接口使用。
 * 已上线模块（如总裁看板）为保持既有 REST 契约，沿用各自 DTO 的字段结构。
 */
public record ApiResponse<T>(boolean ok, String message, T data) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, "ok", data);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data);
    }

    public static <T> ApiResponse<T> fail(String message) {
        return new ApiResponse<>(false, message, null);
    }

    public static <T> ApiResponse<T> fail(String message, T data) {
        return new ApiResponse<>(false, message, data);
    }
}
