package dev.kwangeun.optout.source;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * 로컬 실행용 가상 원천. 날짜를 시드로 써서 같은 날짜는 항상 같은 데이터를 돌려준다(재적재 검증용).
 *
 * <p>실제 원천에서 겪는 형식 문제를 일부러 섞는다: 하이픈·공백·국가번호가 섞인 번호, 자릿수가 모자란 번호,
 * 등록되지 않은 사업군 코드, 같은 날 같은 번호의 중복 요청.
 */
@Component
public class FakeOptOutSource implements OptOutSource {

    static final int RECORDS_PER_DAY = 250;
    static final int PAGE_SIZE = 100;
    private static final String[] SERVICE_CODES = {"LAW", "LABOR", "CPA", "LAW", "LABOR"};

    @Override
    public Page fetch(LocalDate date, int page) {
        List<OptOutRecord> all = generate(date);
        int from = page * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        if (from >= all.size()) {
            return new Page(List.of(), false);
        }
        return new Page(all.subList(from, to), to < all.size());
    }

    private List<OptOutRecord> generate(LocalDate date) {
        Random random = new Random(date.toEpochDay());
        List<OptOutRecord> records = new ArrayList<>(RECORDS_PER_DAY);
        for (int i = 0; i < RECORDS_PER_DAY; i++) {
            String digits = "010" + String.format("%08d", random.nextInt(100_000_000));
            String phone = switch (i % 50) {
                case 7 -> digits.substring(0, 6);                                    // 자릿수 부족
                case 13 -> "+82 " + digits.substring(1, 3) + " " + digits.substring(3, 7) + " " + digits.substring(7);
                case 21 -> digits.substring(0, 3) + "-" + digits.substring(3, 7) + "-" + digits.substring(7);
                case 33 -> records.get(i - 1).rawPhoneNumber();                       // 같은 날 중복 요청
                default -> digits;
            };
            String serviceCode = i % 97 == 50 ? "UNKNOWN" : SERVICE_CODES[random.nextInt(SERVICE_CODES.length)];
            String sameServiceAsPrevious = i % 50 == 33 ? records.get(i - 1).serviceCode() : serviceCode;
            records.add(new OptOutRecord(phone, sameServiceAsPrevious,
                    date.atStartOfDay().plusMinutes(random.nextInt(24 * 60))));
        }
        return records;
    }
}
