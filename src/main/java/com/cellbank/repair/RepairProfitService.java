package com.cellbank.repair;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RepairProfitService {

    private final RepairJobRepository repairJobRepository;

    public RepairProfitService(RepairJobRepository repairJobRepository) {
        this.repairJobRepository = repairJobRepository;
    }

    public Summary summarize(Instant startInclusive, Instant endExclusive) {
        var rows = repairJobRepository.findCompletedRepairProfitRows(
                startInclusive, endExclusive);

        return summarizeRows(rows);
    }

    public ProfitReport getProfitReport(
            Instant startInclusive, Instant endExclusive, ZoneId reportZone) {

        var rows = repairJobRepository.findCompletedRepairProfitRows(
                startInclusive, endExclusive);

        Map<LocalDate, List<CompletedRepairProfitRow>> rowsByDate = new TreeMap<>();

        for (var row : rows) {
            LocalDate date = row.getCompletedAt().atZone(reportZone).toLocalDate();
            rowsByDate.computeIfAbsent(date, key -> new ArrayList<>()).add(row);
        }

        List<DailyRepairProfit> days = new ArrayList<>();

        for (var entry : rowsByDate.entrySet()) {
            var dayRows = entry.getValue();
            var repairs = dayRows.stream()
                    .map(RepairProfitService::toRepairDetail)
                    .toList();

            days.add(new DailyRepairProfit(
                    entry.getKey(), summarizeRows(dayRows), repairs));
        }

        return new ProfitReport(summarizeRows(rows), days);
    }

    private static BigDecimal profitOf(CompletedRepairProfitRow row) {
        if (row.getAgreedPrice() == null) {
            return null;
        }
        return row.getAgreedPrice().subtract(row.getRecordedPartsCost());
    }

    private static RepairDetail toRepairDetail(CompletedRepairProfitRow row) {
        return new RepairDetail(
                row.getRepairId(),
                row.getRepairReference(),
                row.getTechnicianId(),
                row.getTechnicianName(),
                row.getAgreedPrice(),
                row.getRecordedPartsCost(),
                profitOf(row));
    }

    private static Summary summarizeRows(List<CompletedRepairProfitRow> rows) {
        BigDecimal total = BigDecimal.ZERO;
        long calculatedRepairs = 0;
        long missingPriceRepairs = 0;
        long noPartsRecordedRepairs = 0;

        for (var row : rows) {
            BigDecimal profit = profitOf(row);

            if (profit == null) {
                missingPriceRepairs++;
                continue;
            }

            total = total.add(profit);
            calculatedRepairs++;

            if (row.getPartEntries() == 0) {
                noPartsRecordedRepairs++;
            }
        }

        BigDecimal repairProfit = calculatedRepairs == 0 && missingPriceRepairs > 0
                ? null
                : total;

        return new Summary(repairProfit, calculatedRepairs,
                missingPriceRepairs, noPartsRecordedRepairs);
    }

    public record ProfitReport(
            Summary summary,
            List<DailyRepairProfit> days
    ) {
    }

    public record DailyRepairProfit(
            LocalDate date,
            Summary summary,
            List<RepairDetail> repairs
    ) {
    }

    public record RepairDetail(
            Long repairId,
            String repairReference,
            Long technicianId,
            String technicianName,
            BigDecimal agreedPrice,
            BigDecimal recordedPartsCost,
            BigDecimal repairProfit
    ) {
    }

    public record Summary(
            BigDecimal repairProfit,
            long calculatedRepairs,
            long missingPriceRepairs,
            long noPartsRecordedRepairs
    ) {
    }
}