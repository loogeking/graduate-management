package cn.graduate.management.common;

public record ApiResponse<T>(
        String code,
        String message,
        T data
) {
}