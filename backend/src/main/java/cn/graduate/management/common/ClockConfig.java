package cn.graduate.management.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 统一的「今天」来源。
 *
 * <p>校友圈和统计都要按毕业日期判断「是否已毕业」。如果在业务代码里直接调用
 * {@link java.time.LocalDate#now()}，测试毕业日期边界就只能修改系统时间。改为注入
 * {@link Clock}，测试或本地联调时替换成固定时钟即可。</p>
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
