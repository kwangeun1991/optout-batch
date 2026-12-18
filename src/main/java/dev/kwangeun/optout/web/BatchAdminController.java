package dev.kwangeun.optout.web;

import dev.kwangeun.optout.job.BatchJobService;
import dev.kwangeun.optout.job.JobReport;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 수동 실행 API: 원천 장애로 빠진 날짜의 재적재, 비식별화 사전 점검(dryRun).
 * 실제 서비스라면 사내망·관리자 인증 뒤에 둔다.
 */
@RestController
@RequestMapping("/admin/jobs")
public class BatchAdminController {

    private final BatchJobService batchJobService;

    public BatchAdminController(BatchJobService batchJobService) {
        this.batchJobService = batchJobService;
    }

    @PostMapping("/opt-out")
    public JobReport collectOptOuts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return batchJobService.collectOptOuts(date == null ? batchJobService.yesterday() : date);
    }

    @PostMapping("/deidentify")
    public JobReport deidentify(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baseDate,
            @RequestParam(defaultValue = "true") boolean dryRun) {
        return batchJobService.deidentifyMembers(baseDate, dryRun);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
