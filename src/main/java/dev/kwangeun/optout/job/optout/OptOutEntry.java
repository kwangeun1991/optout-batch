package dev.kwangeun.optout.job.optout;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 정규화를 마친 적재 대상. (phoneNumber, serviceCode) 가 유일 키다. */
public record OptOutEntry(String phoneNumber, String serviceCode, LocalDateTime requestedAt, LocalDate sourceDate) {
}
