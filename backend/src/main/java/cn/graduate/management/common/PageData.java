package cn.graduate.management.common;

import java.util.List;

public record PageData<T>(int page, int pageSize, long total, List<T> items) {
}
