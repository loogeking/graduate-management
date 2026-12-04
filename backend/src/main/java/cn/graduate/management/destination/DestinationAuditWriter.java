package cn.graduate.management.destination;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 去向审计写入。审计与业务写入在同一事务中，审计失败时业务一起回滚。
 */
@Service
public class DestinationAuditWriter {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public DestinationAuditWriter(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public void write(
            Long studentProfileId,
            Long currentDestinationId,
            Long sourceSubmissionId,
            Long operatorId,
            String actionType,
            DestinationSnapshot before,
            DestinationSnapshot after
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_AUDIT (
                    student_profile_id, current_destination_id, source_submission_id,
                    operator_id, action_type, before_snapshot, after_snapshot
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                studentProfileId,
                currentDestinationId,
                sourceSubmissionId,
                operatorId,
                actionType,
                toJson(before),
                toJson(after)
        );
    }

    private String toJson(DestinationSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("去向审计快照序列化失败", exception);
        }
    }
}
