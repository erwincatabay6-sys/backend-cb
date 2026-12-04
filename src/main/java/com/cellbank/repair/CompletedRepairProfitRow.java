package com.cellbank.repair;

import java.math.BigDecimal;
import java.time.Instant;

public interface CompletedRepairProfitRow {

    Long getRepairId();
    
    String getRepairReference();
    
    Long getTechnicianId();
    
    String getTechnicianName();
    
    Instant getCompletedAt();

    BigDecimal getAgreedPrice();

    Long getPartEntries();
    
    

    BigDecimal getRecordedPartsCost();
}
