package dev.kwangeun.optout.job;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 스케줄러와 관리 API 가 같은 경로로 배치를 실행하도록 모아 둔 진입점.
 */
@Service
public class BatchJobService {

    private final JobOperator jobOperator;
    private final Job optOutCollectJob;
    private final Job memberDeidentifyJob;
    private final Clock clock;

    public BatchJobService(JobOperator jobOperator,
                           @Qualifier("optOutCollectJob") Job optOutCollectJob,
                           @Qualifier("memberDeidentifyJob") Job memberDeidentifyJob,
                           Clock clock) {
        this.jobOperator = jobOperator;
        this.optOutCollectJob = optOutCollectJob;
        this.memberDeidentifyJob = memberDeidentifyJob;
        this.clock = clock;
    }

    /** 자동 실행 대상 날짜: 실행 시각이 아니라 설정한 시간대(기본 KST) 기준 "어제". */
    public LocalDate yesterday() {
        return LocalDate.now(clock).minusDays(1);
    }

    /**
     * 수신거부 수집. 같은 날짜를 다시 실행(재적재)할 수 있도록 실행마다 runId 를 식별 파라미터로 넣는다.
     * (Spring Batch 는 식별 파라미터가 같은 완료된 실행을 다시 시작하지 않는다)
     * 적재는 upsert 라 같은 날짜를 여러 번 돌려도 행이 늘지 않는다.
     */
    public JobReport collectOptOuts(LocalDate targetDate) {
        if (!targetDate.isBefore(LocalDate.now(clock))) {
            throw new IllegalArgumentException("오늘 이후 날짜는 원천 데이터가 확정되지 않아 수집할 수 없습니다: " + targetDate);
        }
        JobParameters parameters = new JobParametersBuilder()
                .addLocalDate("targetDate", targetDate)
                .addLocalDateTime("requestedAt", LocalDateTime.now(clock), false)
                .addString("runId", UUID.randomUUID().toString())
                .toJobParameters();
        return run(optOutCollectJob, parameters);
    }

    public JobReport deidentifyMembers(LocalDate baseDate, boolean dryRun) {
        JobParameters parameters = new JobParametersBuilder()
                .addLocalDate("baseDate", baseDate)
                .addString("dryRun", Boolean.toString(dryRun))
                .addLocalDateTime("requestedAt", LocalDateTime.now(clock), false)
                .addString("runId", UUID.randomUUID().toString())
                .toJobParameters();
        return run(memberDeidentifyJob, parameters);
    }

    private JobReport run(Job job, JobParameters parameters) {
        try {
            JobExecution execution = jobOperator.start(job, parameters);
            return JobReport.from(execution);
        } catch (Exception e) {
            throw new IllegalStateException("배치를 시작하지 못했습니다: " + job.getName(), e);
        }
    }
}
