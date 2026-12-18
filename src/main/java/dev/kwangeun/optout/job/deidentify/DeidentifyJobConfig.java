package dev.kwangeun.optout.job.deidentify;

import dev.kwangeun.optout.config.BatchProperties;
import dev.kwangeun.optout.job.JobReportListener;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.batch.infrastructure.item.database.JdbcPagingItemReader;
import org.springframework.batch.infrastructure.item.database.Order;
import org.springframework.batch.infrastructure.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.batch.infrastructure.item.database.builder.JdbcPagingItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 개인정보 보유기간 경과 회원 비식별화.
 *
 * <p>dryRun=true 로 먼저 돌려 대상 건수만 확인하고, 건수가 예상과 맞으면 dryRun=false 로 실제 처리한다.
 * 되돌릴 수 없는 작업이라 처음부터 실제 처리로 운영하지 않는다.
 */
@Configuration
public class DeidentifyJobConfig {

    public static final String JOB_NAME = "memberDeidentifyJob";

    @Bean
    public Job memberDeidentifyJob(JobRepository jobRepository, Step memberDeidentifyStep,
                                   JobReportListener reportListener) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(memberDeidentifyStep)
                .listener(reportListener)
                .build();
    }

    @Bean
    public Step memberDeidentifyStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                     JdbcPagingItemReader<MemberRow> expiredMemberReader,
                                     ItemWriter<MemberRow> deidentifyWriter, BatchProperties properties) {
        return new StepBuilder("memberDeidentifyStep", jobRepository)
                .<MemberRow, MemberRow>chunk(properties.chunkSize())
                .transactionManager(transactionManager)
                .reader(expiredMemberReader)
                .processor(MemberRow::deidentify)
                .writer(deidentifyWriter)
                .build();
    }

    /**
     * 처리한 행은 조건(deidentified_at IS NULL)에서 빠진다. OFFSET 페이징이면 다음 페이지가 그만큼 앞당겨져
     * 대상의 절반 가까이를 건너뛰게 된다. JdbcPagingItemReader 는 정렬 키(member_id) 기준
     * "마지막 값보다 큰 행"으로 다음 페이지를 읽으므로 처리 중 행이 빠져도 누락되지 않는다.
     */
    @Bean
    @StepScope
    public JdbcPagingItemReader<MemberRow> expiredMemberReader(
            DataSource dataSource, BatchProperties properties,
            @Value("#{jobParameters['baseDate']}") LocalDate baseDate) throws Exception {
        LocalDateTime threshold = baseDate.minusDays(properties.retentionDays()).atStartOfDay();
        return new JdbcPagingItemReaderBuilder<MemberRow>()
                .name("expiredMemberReader")
                .dataSource(dataSource)
                .selectClause("member_id, name, phone_number, address")
                .fromClause("member_account")
                .whereClause("last_active_at < :threshold AND deidentified_at IS NULL")
                .parameterValues(Map.of("threshold", threshold))
                .sortKeys(Map.of("member_id", Order.ASCENDING))
                .pageSize(properties.chunkSize())
                .rowMapper((rs, rowNum) -> new MemberRow(rs.getLong("member_id"), rs.getString("name"),
                        rs.getString("phone_number"), rs.getString("address")))
                .build();
    }

    @Bean
    @StepScope
    public ItemWriter<MemberRow> deidentifyWriter(DataSource dataSource,
                                                  @Value("#{jobParameters['dryRun']}") Boolean dryRun) {
        if (dryRun == null || dryRun) {
            // 쓰지 않고 건수만 센다. 적재 건수(writeCount)가 "실제로 돌렸다면 처리됐을 건수"가 된다.
            return chunk -> {
            };
        }
        JdbcBatchItemWriter<MemberRow> writer = new JdbcBatchItemWriterBuilder<MemberRow>()
                .dataSource(dataSource)
                // 다른 경로(동시 실행 등)로 이미 처리된 행은 다시 덮어쓰지 않는다.
                .sql("""
                        UPDATE member_account
                           SET name = :name, phone_number = NULL, address = NULL, deidentified_at = :now
                         WHERE member_id = :memberId AND deidentified_at IS NULL
                        """)
                .itemSqlParameterSourceProvider(row -> new MapSqlParameterSource()
                        .addValue("memberId", row.memberId())
                        .addValue("name", row.name())
                        .addValue("now", LocalDateTime.now()))
                .assertUpdates(false)
                .build();
        writer.afterPropertiesSet();
        return writer;
    }
}
