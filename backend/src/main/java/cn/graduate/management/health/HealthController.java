package cn.graduate.management.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse(
                "OK",
                "服务运行中",
                new HealthData(
                        "graduate-management-backend",
                        "UP",
                        Instant.now()
                )
        );
    }

    public record HealthResponse(
            String code,
            String message,
            HealthData data
    ) {
    }

    public record HealthData(
            String service,
            String status,
            Instant timestamp
    ) {
    }
}
