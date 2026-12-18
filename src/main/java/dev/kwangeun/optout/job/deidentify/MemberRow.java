package dev.kwangeun.optout.job.deidentify;

/**
 * 비식별화 대상 회원. 처리 후에는 이름 첫 글자만 남기고 연락처·주소는 지운다.
 */
public record MemberRow(long memberId, String name, String phoneNumber, String address) {

    public MemberRow deidentify() {
        String maskedName = name == null || name.isEmpty() ? "*" : name.charAt(0) + "*".repeat(Math.max(1, name.length() - 1));
        return new MemberRow(memberId, maskedName, null, null);
    }
}
