package dev.kwangeun.optout.job.optout;

import dev.kwangeun.optout.source.OptOutRecord;
import dev.kwangeun.optout.source.OptOutSource;
import dev.kwangeun.optout.source.TransientSourceException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamReader;

/**
 * 원천을 페이지 단위로 읽는다.
 *
 * <p>읽은 위치(페이지, 페이지 안 순번)를 ExecutionContext 에 저장하므로, 작업이 중간에 실패한 뒤
 * 같은 실행을 재시작하면 처음부터가 아니라 마지막 커밋 지점부터 다시 읽는다.
 * 일시 오류(타임아웃·5xx)는 짧게 기다렸다가 다시 요청하고, 횟수를 넘기면 작업을 실패시킨다.
 */
public class OptOutSourceReader implements ItemStreamReader<OptOutRecord> {

    private static final Logger log = LoggerFactory.getLogger(OptOutSourceReader.class);
    private static final String PAGE_KEY = "optout.reader.page";
    private static final String INDEX_KEY = "optout.reader.index";

    private final OptOutSource source;
    private final LocalDate targetDate;
    private final int maxAttempts;
    private final Duration backoff;

    private int page;
    private int indexInPage;
    private List<OptOutRecord> buffer;
    private boolean hasNextPage = true;

    public OptOutSourceReader(OptOutSource source, LocalDate targetDate, int maxAttempts, Duration backoff) {
        this.source = source;
        this.targetDate = targetDate;
        this.maxAttempts = maxAttempts;
        this.backoff = backoff;
    }

    @Override
    public void open(ExecutionContext context) {
        page = context.getInt(PAGE_KEY, 0);
        indexInPage = context.getInt(INDEX_KEY, 0);
        buffer = null;
    }

    @Override
    public void update(ExecutionContext context) {
        context.putInt(PAGE_KEY, page);
        context.putInt(INDEX_KEY, indexInPage);
    }

    @Override
    public OptOutRecord read() {
        while (buffer == null || indexInPage >= buffer.size()) {
            if (buffer != null) {
                if (!hasNextPage) {
                    return null;
                }
                page++;
                indexInPage = 0;
            }
            OptOutSource.Page fetched = fetchWithRetry(page);
            buffer = fetched.records();
            hasNextPage = fetched.hasNext();
            if (buffer.isEmpty() && !hasNextPage) {
                return null;
            }
        }
        return buffer.get(indexInPage++);
    }

    private OptOutSource.Page fetchWithRetry(int pageToFetch) {
        for (int attempt = 1; ; attempt++) {
            try {
                return source.fetch(targetDate, pageToFetch);
            } catch (TransientSourceException e) {
                if (attempt >= maxAttempts) {
                    throw e;
                }
                log.warn("원천 조회 일시 오류, 재시도 {}/{} date={} page={}: {}",
                        attempt, maxAttempts, targetDate, pageToFetch, e.getMessage());
                sleep(backoff.multipliedBy(attempt));
            }
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("재시도 대기 중 중단되었습니다.", e);
        }
    }
}
