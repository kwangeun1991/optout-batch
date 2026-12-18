package dev.kwangeun.optout.job.optout;

/** 등록되지 않은 사업군 코드. 건너뛰고 리포트에 건수를 남긴다. */
public class UnknownServiceCodeException extends RuntimeException {

    public UnknownServiceCodeException(String serviceCode) {
        super("등록되지 않은 사업군 코드입니다: " + serviceCode);
    }
}
