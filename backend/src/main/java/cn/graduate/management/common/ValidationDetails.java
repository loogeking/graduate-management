package cn.graduate.management.common;

import java.util.List;

public record ValidationDetails(List<FieldIssue> errors) {
}
