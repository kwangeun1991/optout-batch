package dev.kwangeun.optout;

import static org.assertj.core.api.Assertions.assertThat;

import dev.kwangeun.optout.job.BatchJobService;
import dev.kwangeun.optout.job.JobReport;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** chunk-size 를 작게 잡아 여러 페이지에 걸쳐 처리할 때 누락이 없는지 본다. */
@SpringBootTest(properties = {
        "app.scheduling.enabled=false",
        "app.demo-data.enabled=false",
        "app.batch.chunk-size=7",
        "app.batch.retention-days=365",
})
class DeidentifyJobTest {

    static final LocalDate BASE = LocalDate.of(2026, 12, 1);

    @Autowired
    BatchJobService batchJobService;
    @Autowired
    JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM member_account").update();
        // 1~50: 보유기간 경과(400일 전), 51~80: 아직 보관(100일 전)
        for (long id = 1; id <= 80; id++) {
            LocalDateTime lastActive = BASE.atStartOfDay().minusDays(id <= 50 ? 400 : 100);
            jdbcClient.sql("INSERT INTO member_account (member_id, name, phone_number, address, last_active_at) "
                            + "VALUES (:id, :name, :phone, :address, :lastActive)")
                    .param("id", id)
                    .param("name", "홍길동")
                    .param("phone", "0101234" + String.format("%04d", id))
                    .param("address", "서울시 예시로 " + id)
                    .param("lastActive", lastActive)
                    .update();
        }
    }

    private long deidentifiedRows() {
        return jdbcClient.sql("SELECT COUNT(*) FROM member_account WHERE deidentified_at IS NOT NULL")
                .query(Long.class).single();
    }

    @Test
    @DisplayName("dryRun 은 대상 건수만 세고 데이터는 바꾸지 않는다")
    void dryRunDoesNotChangeData() {
        JobReport report = batchJobService.deidentifyMembers(BASE, true);

        assertThat(report.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(report.writeCount()).isEqualTo(50);
        assertThat(deidentifiedRows()).isZero();
    }

    @Test
    @DisplayName("처리한 행이 조회 조건에서 빠져도 페이지를 건너뛰지 않고 대상 50명을 모두 처리한다")
    void processesAllPagesWithoutSkipping() {
        JobReport report = batchJobService.deidentifyMembers(BASE, false);

        assertThat(report.writeCount()).isEqualTo(50);
        assertThat(deidentifiedRows()).isEqualTo(50);

        String name = jdbcClient.sql("SELECT name FROM member_account WHERE member_id = 1").query(String.class).single();
        Long remainingContacts = jdbcClient.sql(
                        "SELECT COUNT(*) FROM member_account WHERE member_id <= 50 AND (phone_number IS NOT NULL OR address IS NOT NULL)")
                .query(Long.class).single();
        assertThat(name).isEqualTo("홍**");
        assertThat(remainingContacts).isZero();

        // 보유기간이 남은 회원은 그대로다.
        String kept = jdbcClient.sql("SELECT phone_number FROM member_account WHERE member_id = 51").query(String.class).single();
        assertThat(kept).isEqualTo("01012340051");
    }

    @Test
    @DisplayName("다시 실행하면 이미 처리한 회원은 대상에서 빠져 0건이다")
    void secondRunHasNothingToDo() {
        batchJobService.deidentifyMembers(BASE, false);

        JobReport second = batchJobService.deidentifyMembers(BASE, false);

        assertThat(second.readCount()).isZero();
    }
}
