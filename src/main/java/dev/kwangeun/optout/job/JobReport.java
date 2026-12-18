package dev.kwangeun.optout.job;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.stream.Collectors;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.core.NestedExceptionUtils;

/**
 * 담당자에게 보내는 실행 결과 요약. 매일 도는 배치는 "돌았는지"보다 "몇 건이 빠졌는지"를 바로 알 수 있어야 한다.
 */
public record JobReport(
        String jobName,
        String parameters,
        BatchStatus status,
        long readCount,
        long writeCount,
        long skipCount,
        Duration elapsed,
        String failureSummary
) {

    public static JobReport from(JobExecution execution) {
        long read = 0;
        long write = 0;
        long skip = 0;
        for (StepExecution step : execution.getStepExecutions()) {
            read += step.getReadCount();
            write += step.getWriteCount();
            skip += step.getSkipCount();
        }
        LocalDateTime start = execution.getStartTime() == null ? LocalDateTime.now() : execution.getStartTime();
        LocalDateTime end = execution.getEndTime() == null ? LocalDateTime.now() : execution.getEndTime();

        String failure = execution.getAllFailureExceptions().stream()
                .findFirst()
                // 배치 프레임워크가 감싼 예외(FatalStepExecutionException 등)가 아니라 실제 원인을 보여 준다.
                .map(NestedExceptionUtils::getMostSpecificCause)
                .map(e -> e.getClass().getSimpleName() + ": " + e.getMessage())
                .orElse(null);

        // 사람이 읽는 리포트라 실행 구분용 runId 는 빼고 업무 파라미터만 남긴다.
        String parameters = execution.getJobParameters().parameters().stream()
                .filter(parameter -> !parameter.name().equals("runId"))
                .map(parameter -> parameter.name() + "=" + parameter.value())
                .sorted()
                .collect(Collectors.joining(", "));

        return new JobReport(execution.getJobInstance().getJobName(), parameters,
                execution.getStatus(), read, write, skip, Duration.between(start, end), failure);
    }

    public String toMessage() {
        String base = "[%s] %s 읽음 %d / 적재 %d / 건너뜀 %d (%d초)".formatted(
                status, jobName, readCount, writeCount, skipCount, elapsed.toSeconds());
        return failureSummary == null ? base : base + " - 실패 원인: " + failureSummary;
    }
}
