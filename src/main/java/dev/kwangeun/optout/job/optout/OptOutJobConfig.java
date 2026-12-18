package dev.kwangeun.optout.job.optout;

import dev.kwangeun.optout.config.BatchProperties;
import dev.kwangeun.optout.job.JobReportListener;
import dev.kwangeun.optout.source.OptOutRecord;
import dev.kwangeun.optout.source.OptOutSource;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.batch.infrastructure.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 080 수신거부 일일 수집: 원천 조회 → 번호 정규화·검증 → 수신거부 테이블 upsert.
 */
@Configuration
public class OptOutJobConfig {

    public static final String JOB_NAME = "optOutCollectJob";
    private static final Logger log = LoggerFactory.getLogger(OptOutJobConfig.class);

    /**
     * 같은 날짜를 다시 돌려도 행이 늘지 않도록 (번호, 사업군) 유일 키로 upsert 한다.
     * 요청 시각은 더 늦은 값을 남겨, 오래된 날짜를 나중에 재적재해도 최신 요청 시각이 과거로 돌아가지 않게 한다.
     */
    static final String UPSERT_SQL = """
            INSERT INTO opt_out (phone_number, service_code, requested_at, source_date, updated_at)
            VALUES (:phoneNumber, :serviceCode, :requestedAt, :sourceDate, :updatedAt)
            ON DUPLICATE KEY UPDATE
                requested_at = GREATEST(requested_at, VALUES(requested_at)),
                source_date = GREATEST(source_date, VALUES(source_date)),
                updated_at = VALUES(updated_at)
            """;

    @Bean
    public Job optOutCollectJob(JobRepository jobRepository, Step optOutCollectStep, JobReportListener reportListener) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(optOutCollectStep)
                .listener(reportListener)
                .build();
    }

    @Bean
    public Step optOutCollectStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                  OptOutSourceReader optOutReader, OptOutProcessor optOutProcessor,
                                  JdbcBatchItemWriter<OptOutEntry> optOutWriter, BatchProperties properties) {
        return new StepBuilder("optOutCollectStep", jobRepository)
                .<OptOutRecord, OptOutEntry>chunk(properties.chunkSize())
                .transactionManager(transactionManager)
                .reader(optOutReader)
                .processor(optOutProcessor)
                .writer(optOutWriter)
                // 불량 데이터 몇 건 때문에 그날 수신거부 전체가 적재되지 않으면 광고 문자 발송 사고로 이어진다.
                // 건너뛸 수 있는 오류는 데이터 문제로 한정하고, 그 외 오류(DB 장애 등)는 작업을 실패시킨다.
                .faultTolerant()
                .skip(InvalidPhoneNumberException.class)
                .skip(UnknownServiceCodeException.class)
                .skipLimit(properties.skipLimit())
                .listener(new MaskingSkipListener())
                .build();
    }

    @Bean
    @StepScope
    public OptOutSourceReader optOutReader(OptOutSource source,
                                           @Value("#{jobParameters['targetDate']}") LocalDate targetDate) {
        return new OptOutSourceReader(source, targetDate, 3, Duration.ofMillis(200));
    }

    @Bean
    @StepScope
    public OptOutProcessor optOutProcessor(BatchProperties properties,
                                           @Value("#{jobParameters['targetDate']}") LocalDate targetDate) {
        return new OptOutProcessor(properties.serviceCodes(), targetDate);
    }

    @Bean
    public JdbcBatchItemWriter<OptOutEntry> optOutWriter(DataSource dataSource) {
        return new JdbcBatchItemWriterBuilder<OptOutEntry>()
                .dataSource(dataSource)
                .sql(UPSERT_SQL)
                .itemSqlParameterSourceProvider(entry -> new MapSqlParameterSource()
                        .addValue("phoneNumber", entry.phoneNumber())
                        .addValue("serviceCode", entry.serviceCode())
                        .addValue("requestedAt", entry.requestedAt())
                        .addValue("sourceDate", entry.sourceDate())
                        .addValue("updatedAt", LocalDateTime.now()))
                // upsert 는 기존 행을 고칠 때 영향 행 수가 1이 아니라서 "1건 갱신" 검증을 끈다.
                .assertUpdates(false)
                .build();
    }

    /** 건너뛴 건은 원인만 남긴다. 예외 메시지에는 이미 마스킹된 번호만 들어 있다. */
    static class MaskingSkipListener implements SkipListener<OptOutRecord, OptOutEntry> {

        @Override
        public void onSkipInProcess(OptOutRecord item, Throwable t) {
            log.warn("건너뜀: {} (service={})", t.getMessage(), item.serviceCode());
        }
    }
}
