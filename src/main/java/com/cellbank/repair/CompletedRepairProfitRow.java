package com.cellbank.repair;

import java.math.BigDecimal;
import java.time.Instant;

public interface CompletedRepairProfitRow {

    Long getRepairId();

    Instant getCompletedAt();

    BigDecimal getAgreedPrice();

    Long getPartEntries();

    BigDecimal getRecordedPartsCost();
}
