package dev.kwangeun.optout.config;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 로컬 실행용 가상 회원 1,000명. 마지막 활동일을 최근 3년에 고르게 흩어 둔다.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoMemberInitializer implements ApplicationRunner {

    private static final String[] FAMILY = {"김", "이", "박", "최", "정"};
    private static final String[] GIVEN = {"민준", "서연", "도윤", "하은", "지호"};

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public DemoMemberInitializer(JdbcTemplate jdbcTemplate, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_account", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        Random random = new Random(7);
        LocalDateTime now = LocalDateTime.now(clock);
        List<Object[]> rows = new ArrayList<>();
        for (long id = 1; id <= 1_000; id++) {
            rows.add(new Object[]{
                    id,
                    FAMILY[random.nextInt(FAMILY.length)] + GIVEN[random.nextInt(GIVEN.length)],
                    "010" + String.format("%08d", random.nextInt(100_000_000)),
                    "서울시 가상구 예시로 " + id,
                    Timestamp.valueOf(now.minusDays(random.nextInt(365 * 3))),
            });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO member_account (member_id, name, phone_number, address, last_active_at) VALUES (?, ?, ?, ?, ?)",
                rows);
    }
}
