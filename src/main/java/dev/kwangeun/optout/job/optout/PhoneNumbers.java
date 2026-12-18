package dev.kwangeun.optout.job.optout;

import java.util.regex.Pattern;

/**
 * 전화번호 정규화와 로그용 마스킹.
 */
public final class PhoneNumbers {

    private static final Pattern MOBILE = Pattern.compile("^01[016789]\\d{7,8}$");

    private PhoneNumbers() {
    }

    /**
     * "+82 10 1234 5678", "010-1234-5678" 을 모두 "01012345678" 로 맞춘다.
     * 형식이 다른 같은 번호가 서로 다른 행으로 쌓이면 수신거부 대상인데도 광고 문자가 나간다.
     *
     * @throws InvalidPhoneNumberException 휴대전화 번호로 볼 수 없는 값
     */
    public static String normalize(String raw) {
        if (raw == null) {
            throw new InvalidPhoneNumberException("(null)");
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (raw.strip().startsWith("+82") && digits.startsWith("82")) {
            digits = "0" + digits.substring(2);
        }
        if (!MOBILE.matcher(digits).matches()) {
            throw new InvalidPhoneNumberException(mask(digits));
        }
        return digits;
    }

    /** 로그·리포트에 번호 전체가 남지 않도록 가운데를 가린다. 01012345678 → 010****5678 */
    public static String mask(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
