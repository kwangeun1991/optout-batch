package dev.kwangeun.optout.source;

import java.time.LocalDate;
import java.util.List;

/**
 * 수신거부 원천. 실제 통신사 API 연동은 이 인터페이스 구현만 바꾸면 된다.
 */
public interface OptOutSource {

    /**
     * @param page 0 부터 시작
     * @throws TransientSourceException 네트워크 오류·5xx 처럼 다시 시도하면 성공할 수 있는 오류
     */
    Page fetch(LocalDate date, int page);

    record Page(List<OptOutRecord> records, boolean hasNext) {
    }
}
