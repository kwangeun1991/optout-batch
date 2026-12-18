package dev.kwangeun.optout.config;

import java.time.ZoneId;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param zone          처리 날짜를 정하는 기준 시간대. 서버가 UTC 여도 "어제"는 한국 시간 기준이어야 한다.
 * @param serviceCodes  수신거부를 적재할 사업군 코드. 목록에 없는 코드는 잘못된 데이터로 보고 건너뛴다.
 * @param chunkSize     한 트랜잭션에서 쓰는 건수
 * @param skipLimit     건너뛸 수 있는 불량 데이터 수. 넘으면 원천 데이터 자체가 이상하다고 보고 작업을 실패시킨다.
 * @param retentionDays 마지막 활동 후 개인정보를 보관하는 기간 (비식별화 기준)
 * @param deidentifyDryRun 자동 실행 시 비식별화를 건수 확인만 할지 여부. 대상 건수를 며칠 확인한 뒤 false 로 바꾼다.
 */
@ConfigurationProperties(prefix = "app.batch")
public record BatchProperties(
        ZoneId zone,
        Set<String> serviceCodes,
        int chunkSize,
        int skipLimit,
        int retentionDays,
        boolean deidentifyDryRun
) {
    public BatchProperties {
        zone = zone == null ? ZoneId.of("Asia/Seoul") : zone;
        serviceCodes = serviceCodes == null ? Set.of() : Set.copyOf(serviceCodes);
        chunkSize = chunkSize <= 0 ? 100 : chunkSize;
        skipLimit = skipLimit < 0 ? 0 : skipLimit;
        retentionDays = retentionDays <= 0 ? 365 : retentionDays;
    }
}
