package dev.kwangeun.optout.job.optout;

import dev.kwangeun.optout.source.OptOutRecord;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.batch.infrastructure.item.ItemProcessor;

public class OptOutProcessor implements ItemProcessor<OptOutRecord, OptOutEntry> {

    private final Set<String> serviceCodes;
    private final LocalDate sourceDate;

    public OptOutProcessor(Set<String> serviceCodes, LocalDate sourceDate) {
        this.serviceCodes = serviceCodes;
        this.sourceDate = sourceDate;
    }

    @Override
    public OptOutEntry process(OptOutRecord record) {
        if (!serviceCodes.contains(record.serviceCode())) {
            throw new UnknownServiceCodeException(record.serviceCode());
        }
        return new OptOutEntry(PhoneNumbers.normalize(record.rawPhoneNumber()), record.serviceCode(),
                record.requestedAt(), sourceDate);
    }
}
