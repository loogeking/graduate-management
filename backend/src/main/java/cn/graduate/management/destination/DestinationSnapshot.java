package cn.graduate.management.destination;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 当前去向的审计快照，序列化为 JSON 保存到 DESTINATION_AUDIT 的前后快照字段。
 */
public record DestinationSnapshot(
        Long currentDestinationId,
        Long studentProfileId,
        String destinationType,
        String employerOrSchool,
        String studyMajor,
        String locationProvince,
        String locationCity,
        LocalDate employmentDate,
        LocalDate enrollmentDate,
        Long sourceSubmissionId,
        LocalDateTime deletedAt
) {
}
