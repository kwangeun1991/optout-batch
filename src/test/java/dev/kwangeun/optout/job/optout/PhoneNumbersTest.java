package dev.kwangeun.optout.job.optout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

    @Test
    @DisplayName("여러 형식의 같은 번호를 하나로 정규화한다")
    void normalize() {
        assertThat(PhoneNumbers.normalize("010-1234-5678")).isEqualTo("01012345678");
        assertThat(PhoneNumbers.normalize("+82 10 1234 5678")).isEqualTo("01012345678");
        assertThat(PhoneNumbers.normalize(" 01012345678 ")).isEqualTo("01012345678");
        assertThat(PhoneNumbers.normalize("011-123-4567")).isEqualTo("0111234567");
    }

    @Test
    @DisplayName("휴대전화 번호가 아니면 예외를 던지고, 메시지에는 마스킹된 값만 담는다")
    void rejectInvalid() {
        assertThatThrownBy(() -> PhoneNumbers.normalize("010123"))
                .isInstanceOf(InvalidPhoneNumberException.class);
        assertThatThrownBy(() -> PhoneNumbers.normalize("02-123-45678"))
                .isInstanceOf(InvalidPhoneNumberException.class)
                .hasMessageNotContaining("12345678");
        assertThatThrownBy(() -> PhoneNumbers.normalize(null))
                .isInstanceOf(InvalidPhoneNumberException.class);
    }

    @Test
    void mask() {
        assertThat(PhoneNumbers.mask("01012345678")).isEqualTo("010****5678");
        assertThat(PhoneNumbers.mask("123")).isEqualTo("***");
    }
}
