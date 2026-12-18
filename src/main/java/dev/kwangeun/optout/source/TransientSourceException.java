package dev.kwangeun.optout.source;

/** 재시도하면 성공할 수 있는 원천 오류 (타임아웃, 5xx 등). */
public class TransientSourceException extends RuntimeException {

    public TransientSourceException(String message) {
        super(message);
    }
}
