package dev.kwangeun.optout.job;

import dev.kwangeun.optout.config.BatchProperties;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 자동 실행. 서버 여러 대에서 동시에 돌지 않도록 실제 운영에서는 배치 전용 인스턴스 한 대에서만 켠다
 * (app.scheduling.enabled).
 */
@Component
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true")
public class DailyBatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(DailyBatchScheduler.class);

    private final BatchJobService batchJobService;
    private final BatchProperties properties;
    private final Clock clock;

    public DailyBatchScheduler(BatchJobService batchJobService, BatchProperties properties, Clock clock) {
        this.batchJobService = batchJobService;
        this.properties = properties;
        this.clock = clock;
    }

    /** 통신사가 전날 수신거부 목록을 새벽에 확정하므로 아침에 전날분을 수집한다. */
    @Scheduled(cron = "${app.batch.opt-out-cron:0 30 6 * * *}", zone = "${app.batch.zone:Asia/Seoul}")
    public void collectYesterdayOptOuts() {
        JobReport report = batchJobService.collectOptOuts(batchJobService.yesterday());
        log.info("자동 실행 완료: {}", report.toMessage());
    }

    @Scheduled(cron = "${app.batch.deidentify-cron:0 0 4 * * *}", zone = "${app.batch.zone:Asia/Seoul}")
    public void deidentifyExpiredMembers() {
        JobReport report = batchJobService.deidentifyMembers(LocalDate.now(clock), properties.deidentifyDryRun());
        log.info("자동 실행 완료: {}", report.toMessage());
    }
}
