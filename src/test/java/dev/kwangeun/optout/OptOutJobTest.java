package dev.kwangeun.optout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.kwangeun.optout.job.BatchJobService;
import dev.kwangeun.optout.job.JobReport;
import dev.kwangeun.optout.source.FakeOptOutSource;
import dev.kwangeun.optout.source.OptOutSource;
import dev.kwangeun.optout.source.TransientSourceException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(properties = {
        "app.scheduling.enabled=false",
        "app.demo-data.enabled=false",
})
class OptOutJobTest {

    /** 2026-12-02 00:30 KST (= 12-01 15:30 UTC). 서버 시간대가 UTC 여도 "어제"는 12-01 이어야 한다. */
    static final Instant NOW = Instant.parse("2026-12-01T15:30:00Z");
    static final LocalDate TARGET = LocalDate.of(2026, 12, 1);

    @TestConfiguration
    static class TestConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneId.of("Asia/Seoul"));
        }

        /** 실패를 주입할 수 있는 원천. 기본은 가상 원천을 그대로 돌려준다. */
        @Bean
        @Primary
        FlakySource flakySource(FakeOptOutSource fake) {
            return new FlakySource(fake);
        }
    }

    static class FlakySource implements OptOutSource {

        private final FakeOptOutSource delegate;
        final AtomicInteger remainingFailures = new AtomicInteger();
        final AtomicInteger calls = new AtomicInteger();

        FlakySource(FakeOptOutSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public Page fetch(LocalDate date, int page) {
            calls.incrementAndGet();
            if (page == 1 && remainingFailures.getAndDecrement() > 0) {
                throw new TransientSourceException("503 Service Unavailable");
            }
            return delegate.fetch(date, page);
        }
    }

    @Autowired
    BatchJobService batchJobService;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    FlakySource flakySource;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM opt_out").update();
        flakySource.remainingFailures.set(0);
        flakySource.calls.set(0);
    }

    private long optOutRows() {
        return jdbcClient.sql("SELECT COUNT(*) FROM opt_out").query(Long.class).single();
    }

    @Test
    @DisplayName("자동 실행 날짜는 서버 시간대와 무관하게 KST 기준 어제다")
    void yesterdayInKst() {
        assertThat(batchJobService.yesterday()).isEqualTo(TARGET);
    }

    @Test
    @DisplayName("불량 데이터는 건너뛰고 나머지를 적재한다: 250건 중 번호 오류 5 + 미등록 사업군 3 = 8건 건너뜀")
    void collectsAndSkipsBadRecords() {
        JobReport report = batchJobService.collectOptOuts(TARGET);

        assertThat(report.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(report.readCount()).isEqualTo(250);
        assertThat(report.skipCount()).isEqualTo(8);
        assertThat(report.writeCount()).isEqualTo(242);
        // 같은 날 같은 번호 중복 요청 5건은 한 행으로 합쳐진다.
        assertThat(optOutRows()).isEqualTo(237);
    }

    @Test
    @DisplayName("+82·하이픈 형식 번호도 같은 형식으로 저장한다")
    void normalizesPhoneNumbers() {
        batchJobService.collectOptOuts(TARGET);

        long nonNormalized = jdbcClient.sql("SELECT COUNT(*) FROM opt_out WHERE phone_number NOT LIKE '010%' OR LENGTH(phone_number) <> 11")
                .query(Long.class).single();
        assertThat(nonNormalized).isZero();
    }

    @Test
    @DisplayName("같은 날짜를 다시 실행해도 행 수가 그대로다 (멱등 재적재)")
    void rerunIsIdempotent() {
        batchJobService.collectOptOuts(TARGET);
        long first = optOutRows();

        JobReport second = batchJobService.collectOptOuts(TARGET);

        assertThat(second.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(optOutRows()).isEqualTo(first);
    }

    @Test
    @DisplayName("원천 일시 오류는 재시도해서 성공한다")
    void retriesTransientFailure() {
        flakySource.remainingFailures.set(2);

        JobReport report = batchJobService.collectOptOuts(TARGET);

        assertThat(report.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(optOutRows()).isEqualTo(237);
        assertThat(flakySource.calls.get()).isEqualTo(3 + 2); // 페이지 3개 + 실패 2회
    }

    @Test
    @DisplayName("재시도 횟수를 넘긴 원천 장애는 작업을 실패시키고 실패 원인을 리포트에 남긴다")
    void failsAfterRetriesExhausted() {
        flakySource.remainingFailures.set(10);

        JobReport report = batchJobService.collectOptOuts(TARGET);

        assertThat(report.status()).isEqualTo(BatchStatus.FAILED);
        assertThat(report.failureSummary()).contains("503");
        // 첫 페이지는 이미 커밋되어 남아 있다. 원천 복구 후 같은 날짜를 다시 돌리면 upsert 로 나머지가 채워진다.
        assertThat(optOutRows()).isBetween(1L, 236L);

        flakySource.remainingFailures.set(0);
        batchJobService.collectOptOuts(TARGET);
        assertThat(optOutRows()).isEqualTo(237);
    }

    @Test
    @DisplayName("오늘 이후 날짜는 수집하지 않는다")
    void rejectsFutureDate() {
        assertThatThrownBy(() -> batchJobService.collectOptOuts(TARGET.plusDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
