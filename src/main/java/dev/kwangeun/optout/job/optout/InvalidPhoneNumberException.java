package dev.kwangeun.optout.job.optout;

/** 건너뛰어도 되는 불량 데이터. 메시지에는 마스킹한 번호만 담는다. */
public class InvalidPhoneNumberException extends RuntimeException {

    public InvalidPhoneNumberException(String maskedValue) {
        super("휴대전화 번호 형식이 아닙니다: " + maskedValue);
    }
}
