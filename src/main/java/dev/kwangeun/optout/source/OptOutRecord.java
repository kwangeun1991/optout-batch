package dev.kwangeun.optout.source;

import java.time.LocalDateTime;

/**
 * 외부(통신사) 수신거부 원천 데이터 한 건. 전화번호 형식이 제각각이라 정규화 전 값을 그대로 담는다.
 */
public record OptOutRecord(String rawPhoneNumber, String serviceCode, LocalDateTime requestedAt) {
}
