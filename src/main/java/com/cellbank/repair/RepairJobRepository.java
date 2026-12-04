package com.cellbank.repair;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepairJobRepository extends JpaRepository<RepairJob, Long> {
	
    Optional<RepairJob> findByTrackingCode(String trackingCode);
    
    boolean existsByTrackingCode(String trackingCode);

    List<RepairJob> findByDeviceIdOrderByCreatedAtDescIdDesc(Long deviceId);

    @Query("""
            select r from RepairJob r
            where r.deviceId in (
                select d.id from Device d
                where d.customerId = :customerId
            )
            order by r.createdAt desc, r.id desc
            """)
    List<RepairJob> findCustomerRepairs(
            @Param("customerId") Long customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RepairJob r where r.id = :repairId")
    Optional<RepairJob> findByIdForUpdate(
            @Param("repairId") Long repairId);
    
    List<RepairJob> findByAssignedTechnicianIdOrderByUpdatedAtDescIdDesc(
            Long assignedTechnicianId);

    @Query("""
            select r.assignedTechnicianId as technicianId,
                   r.status as status,
                   count(r) as repairCount
            from RepairJob r
            where r.assignedTechnicianId is not null
            group by r.assignedTechnicianId, r.status
            """)
    List<TechnicianStatusCount> countRepairsByTechnicianAndStatus();
    
    List<RepairJob>
    findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(
            Instant startInclusive,
            Instant endExclusive);

    List<RepairJob>
    findByCreatedAtGreaterThanEqualOrderByCreatedAtDescIdDesc(
            Instant startInclusive);

    List<RepairJob>
    findByCreatedAtLessThanOrderByCreatedAtDescIdDesc(
            Instant endExclusive);
    
    long countByCreatedByIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                Long createdById,
                Instant startInclusive,
                Instant endExclusive);

    interface TechnicianStatusCount {

        Long getTechnicianId();

        RepairStatus getStatus();

        Long getRepairCount();
        
        
    }
    
    @Query(value = """
            WITH completions AS (
                SELECT repair_job_id, MIN(changed_at) AS completed_at
                FROM public.repair_status_history
                WHERE new_status = 'COMPLETED'
                GROUP BY repair_job_id
            )
            SELECT
                r.id AS "repairId",
                r.repair_reference AS "repairReference",
                r.assigned_technician_id AS "technicianId",
                tech.full_name AS "technicianName",
                c.completed_at AS "completedAt",
                r.agreed_price AS "agreedPrice",
                COUNT(p.repair_job_id) AS "partEntries",
                COALESCE(SUM(p.quantity * p.unit_cost), 0) AS "recordedPartsCost"
            FROM public.repair_jobs r
            JOIN completions c ON c.repair_job_id = r.id
            LEFT JOIN public.users tech ON tech.id = r.assigned_technician_id
            LEFT JOIN public.repair_part_usage p ON p.repair_job_id = r.id
            WHERE r.status = 'COMPLETED'
              AND (CAST(:startInclusive AS timestamptz) IS NULL
                   OR c.completed_at >= :startInclusive)
              AND (CAST(:endExclusive AS timestamptz) IS NULL
                   OR c.completed_at < :endExclusive)
            GROUP BY r.id, c.completed_at, r.agreed_price, tech.full_name
            ORDER BY c.completed_at DESC, r.id DESC
            """, nativeQuery = true)
    List<CompletedRepairProfitRow> findCompletedRepairProfitRows(
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);
    
}