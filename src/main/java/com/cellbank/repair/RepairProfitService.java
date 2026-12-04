package com.cellbank.repair;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepairProfitService {

    private final RepairJobRepository repairJobRepository;

    public RepairProfitService(RepairJobRepository repairJobRepository) {
        this.repairJobRepository = repairJobRepository;
    }

    @Transactional(readOnly = true)
    public Summary summarize(Instant startInclusive, Instant endExclusive) {
        var repairs = repairJobRepository.findCompletedRepairProfitRows(
                startInclusive, endExclusive);

        BigDecimal total = BigDecimal.ZERO;
        long calculatedRepairs = 0;
        long missingPriceRepairs = 0;
        long noPartsRecordedRepairs = 0;

        for (CompletedRepairProfitRow repair : repairs) {
            if (repair.getAgreedPrice() == null) {
                missingPriceRepairs++;
                continue;
            }

            if (repair.getPartEntries() == 0) {
                noPartsRecordedRepairs++;
            }

            BigDecimal profit = repair.getAgreedPrice()
                    .subtract(repair.getRecordedPartsCost());

            total = total.add(profit);
            calculatedRepairs++;
        }

        // An empty period totals zero. Unpriced repairs have unknown profit.
        BigDecimal repairProfit = calculatedRepairs == 0 && missingPriceRepairs > 0
                ? null
                : total;

        return new Summary(repairProfit, calculatedRepairs,
                missingPriceRepairs, noPartsRecordedRepairs);
    }

    public record Summary(
            BigDecimal repairProfit,
            long calculatedRepairs,
            long missingPriceRepairs,
            long noPartsRecordedRepairs) {
    }
}