package dev.kwangeun.optout.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 배치 결과 알림. 사내 메신저·메일 연동은 구현을 추가하면 된다.
 */
public interface ReportNotifier {

    void send(JobReport report);

    @Component
    class LoggingReportNotifier implements ReportNotifier {

        private static final Logger log = LoggerFactory.getLogger(LoggingReportNotifier.class);

        @Override
        public void send(JobReport report) {
            if (report.failureSummary() == null) {
                log.info(report.toMessage());
            } else {
                log.error(report.toMessage());
            }
        }
    }
}
