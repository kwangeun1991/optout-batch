package dev.kwangeun.optout.job;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.stereotype.Component;

/**
 * 작업이 끝나면 성공·실패와 관계없이 결과를 알린다.
 * 알림 전송이 실패해도 배치 결과(상태)는 바뀌지 않도록 예외를 삼키고 로그만 남긴다.
 */
@Component
public class JobReportListener implements JobExecutionListener {

    private static final Logger log = LoggerFactory.getLogger(JobReportListener.class);

    private final List<ReportNotifier> notifiers;

    public JobReportListener(List<ReportNotifier> notifiers) {
        this.notifiers = notifiers;
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        JobReport report = JobReport.from(jobExecution);
        for (ReportNotifier notifier : notifiers) {
            try {
                notifier.send(report);
            } catch (RuntimeException e) {
                log.error("배치 결과 알림 실패 notifier={}", notifier.getClass().getSimpleName(), e);
            }
        }
    }
}
