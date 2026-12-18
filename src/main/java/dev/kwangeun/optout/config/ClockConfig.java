package dev.kwangeun.optout.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 날짜 계산을 테스트에서 고정할 수 있도록 Clock 을 빈으로 둔다. */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock(BatchProperties properties) {
        return Clock.system(properties.zone());
    }
}
