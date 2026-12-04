package com.cellbank.repair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.cellbank.report.ReportResponse;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(
        named = "CELLBANK_PROFIT_TEST_DB_URL",
        matches = "jdbc:postgresql://(127\\.0\\.0\\.1|localhost):[0-9]+/cellbank_profit_test")
class RepairProfitPostgresTests {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    private static final LocalDate FRIDAY = MONDAY.plusDays(4);
    private static final String ADMIN = "profit-test-admin";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RepairJobRepository repository;

    @Autowired
    private RepairProfitService profitService;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilter;

    private MockMvc http;
    private long adminId;
    private long deviceId;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("CELLBANK_PROFIT_TEST_DB_URL"));
    }

    @BeforeEach
    void setUp() {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class))
                .isEqualTo("cellbank_profit_test");
        http = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilter).build();

        adminId = createStaff(ADMIN, "ADMIN");
        long customerId = jdbc.queryForObject("""
                INSERT INTO public.customers (full_name, phone)
                VALUES ('Profit fixture customer', '0000000000') RETURNING id
                """, Long.class);
        deviceId = jdbc.queryForObject("""
                INSERT INTO public.devices (customer_id, device_type, brand, model)
                VALUES (?, 'Laptop', 'Fixture', 'Test device') RETURNING id
                """, Long.class, customerId);
    }

    @Test
    void nativeProjectionUsesFridayCompletionAndMultipliesUnitCost() {
        Instant fridayNoon = at(FRIDAY, LocalTime.NOON);
        long repairId = completionWithDeposit();

        assertThat(repository.findCompletedRepairProfitRows(start(MONDAY), start(MONDAY.plusDays(1))))
                .isEmpty();
        assertThat(repository.findCompletedRepairProfitRows(start(FRIDAY), start(FRIDAY.plusDays(1))))
                .singleElement().satisfies(row -> {
                    assertThat(row.getRepairId()).isEqualTo(repairId);
                    assertThat(row.getCompletedAt()).isEqualTo(fridayNoon);
                    assertThat(row.getAgreedPrice()).isEqualByComparingTo("2500");
                    assertThat(row.getPartEntries()).isEqualTo(1L);
                    assertThat(row.getRecordedPartsCost()).isEqualByComparingTo("900");
                });
    }

    @Test
    void fridayReportShows1600ProfitDespiteMondayIntakeAnd500Deposit() throws Exception {
        completionWithDeposit();

        http.perform(get("/api/reports").param("startDate", FRIDAY.toString())
                .param("endDate", FRIDAY.toString()).session(session(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repairProfitSummary.repairProfit").value(1600.0))
                .andExpect(jsonPath("$.repairProfitSummary.calculatedRepairs").value(1));
        http.perform(get("/api/reports").param("startDate", MONDAY.toString())
                .param("endDate", MONDAY.toString()).session(session(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repairProfitSummary.repairProfit").value(0))
                .andExpect(jsonPath("$.repairProfitSummary.calculatedRepairs").value(0));
    }

    @Test
    void singleDayIncludesLocalStartMidnightAndExcludesFollowingMidnight() throws Exception {
        LocalDate saturday = FRIDAY.plusDays(1);
        completedRepair("BEFORE", "50", start(MONDAY), start(FRIDAY).minusSeconds(1));
        completedRepair("LOWER", "100", start(MONDAY), start(FRIDAY));
        completedRepair("UPPER", "400", start(MONDAY), start(saturday));

        var fridayReport = readReport(reportBetween(FRIDAY, FRIDAY));
        assertThat(fridayReport.timeZone()).isEqualTo(MANILA.getId());
        assertSummary(fridayReport.repairProfitSummary(), "100", 1, 0, 1);
        assertThat(fridayReport.dailyRepairProfit()).singleElement().satisfies(day -> {
            assertThat(day.date()).isEqualTo(FRIDAY);
            assertThat(day.repairs()).extracting(RepairProfitService.RepairDetail::repairReference)
                    .containsExactly("TEST-LOWER");
        });

        var bothDays = readReport(reportBetween(FRIDAY, saturday)).dailyRepairProfit();
        assertThat(bothDays).extracting(RepairProfitService.DailyRepairProfit::date)
                .containsExactly(FRIDAY, saturday);
        assertThat(bothDays.get(1).repairs())
                .extracting(RepairProfitService.RepairDetail::repairReference)
                .containsExactly("TEST-UPPER");
    }

    @Test
    void dailyRepairsAppearOnceUnderTheirAssignedTechnician() throws Exception {
        long firstTechnician = createNamedStaff("profit-tech-a", "Ana Santos", "TECHNICIAN");
        long secondTechnician = createNamedStaff("profit-tech-b", "Ben Reyes", "TECHNICIAN");
        long frontDesk = createNamedStaff("profit-desk", "Lina Cruz", "FRONT_DESK");
        Instant completedAt = at(FRIDAY, LocalTime.NOON);
        long first = completedRepair("ANA", "300", start(MONDAY), completedAt,
                firstTechnician, frontDesk);
        long second = completedRepair("BEN", "200", start(MONDAY), completedAt,
                secondTechnician, frontDesk);
        long unassigned = completedRepair("UNASSIGNED", "100", start(MONDAY), completedAt,
                null, frontDesk);
        part(first, 1, "10");
        part(first, 2, "20");

        var response = readReport(reportBetween(FRIDAY, FRIDAY));
        assertThat(response.dailyRepairProfit()).singleElement().satisfies(day -> {
            assertThat(day.date()).isEqualTo(FRIDAY);
            assertSummary(day.summary(), "550", 3, 0, 2);
            assertThat(day.repairs())
                    .extracting(RepairProfitService.RepairDetail::repairId,
                            RepairProfitService.RepairDetail::repairReference,
                            RepairProfitService.RepairDetail::technicianId,
                            RepairProfitService.RepairDetail::technicianName)
                    .containsExactlyInAnyOrder(
                            tuple(first, "TEST-ANA", firstTechnician, "Ana Santos"),
                            tuple(second, "TEST-BEN", secondTechnician, "Ben Reyes"),
                            tuple(unassigned, "TEST-UNASSIGNED", null, null));
        });
    }

    @Test
    void dailyRepairProfitsReconcileAcrossPricedMixedAndUnpricedDays() throws Exception {
        LocalDate saturday = FRIDAY.plusDays(1);
        LocalDate sunday = saturday.plusDays(1);
        long withDeposit = completionWithDeposit();
        long loss = completedRepair("LOSS", "100", start(MONDAY), start(FRIDAY));
        part(loss, 2, "175");
        long missingFriday = completedRepair("MISSING-FRI", null, start(MONDAY), start(FRIDAY));
        long gain = completedRepair("GAIN", "50", start(MONDAY), start(saturday));
        long missingSunday = completedRepair("MISSING-SUN", null, start(MONDAY), start(sunday));
        long anotherMissingSunday = completedRepair("ALSO-MISSING-SUN", null, start(MONDAY), start(sunday));
        part(missingSunday, 1, "25");

        var response = readReport(reportBetween(FRIDAY, sunday)
                .andExpect(jsonPath("$.dailyRepairProfit[2].summary.repairProfit").value(nullValue()))
                .andExpect(jsonPath("$.dailyRepairProfit[2].repairs[0].repairProfit").value(nullValue()))
                .andExpect(jsonPath("$.dailyRepairProfit[2].repairs[1].repairProfit").value(nullValue())));
        var days = response.dailyRepairProfit();
        assertThat(days).extracting(RepairProfitService.DailyRepairProfit::date)
                .containsExactly(FRIDAY, saturday, sunday);
        assertSummary(response.repairProfitSummary(), "1400", 3, 3, 1);
        assertSummary(days.get(0).summary(), "1350", 2, 1, 0);
        assertSummary(days.get(1).summary(), "50", 1, 0, 1);
        assertSummary(days.get(2).summary(), null, 0, 2, 0);

        var fridayRepairs = days.get(0).repairs();
        assertThat(fridayRepairs).extracting(RepairProfitService.RepairDetail::repairId)
                .containsExactlyInAnyOrder(withDeposit, loss, missingFriday);
        assertRepairProfit(fridayRepairs, withDeposit, "1600");
        assertRepairProfit(fridayRepairs, loss, "-250");
        assertRepairProfit(fridayRepairs, missingFriday, null);
        assertThat(days.get(1).repairs()).hasSize(1);
        assertRepairProfit(days.get(1).repairs(), gain, "50");
        assertThat(days.get(2).repairs()).hasSize(2);
        assertRepairProfit(days.get(2).repairs(), missingSunday, null);
        assertRepairProfit(days.get(2).repairs(), anotherMissingSunday, null);

        var empty = readReport(reportBetween(MONDAY, MONDAY));
        assertThat(empty.dailyRepairProfit()).isEmpty();
        assertSummary(empty.repairProfitSummary(), "0", 0, 0, 0);
    }

    @Test
    void emptyAndUnpricedOnlyPeriodsReturnDifferentProfitValues() {
        Instant fridayNoon = at(FRIDAY, LocalTime.NOON);
        completedRepair("UNPRICED", null, start(MONDAY), fridayNoon);

        assertSummary(profitService.summarize(start(MONDAY), start(MONDAY.plusDays(1))),
                "0", 0, 0, 0);
        assertSummary(profitService.summarize(start(FRIDAY), start(FRIDAY.plusDays(1))),
                null, 0, 1, 0);
    }

    @Test
    void mixedPeriodCountsUnpricedRepairsAndKeepsALossNegative() {
        Instant fridayNoon = at(FRIDAY, LocalTime.NOON);
        completedRepair("UNPRICED", null, start(MONDAY), fridayNoon);
        long loss = completedRepair("LOSS", "100", start(MONDAY), fridayNoon);
        part(loss, 2, "175");
        long gain = completedRepair("GAIN", "75", start(MONDAY), fridayNoon);
        part(gain, 1, "25");

        assertSummary(profitService.summarize(start(FRIDAY), start(FRIDAY.plusDays(1))),
                "-200", 2, 1, 0);
    }

    @Test
    void noPartRowsAndRecordedZeroCostPartHaveEqualProfitButDifferentCounts() {
        completedRepair("NO-PART", "250", start(MONDAY), at(FRIDAY, LocalTime.NOON));
        long zeroCost = completedRepair("ZERO-COST", "250", start(MONDAY),
                at(FRIDAY.plusDays(1), LocalTime.NOON));
        part(zeroCost, 1, "0");

        assertSummary(profitService.summarize(start(FRIDAY), start(FRIDAY.plusDays(1))),
                "250", 1, 0, 1);
        assertSummary(profitService.summarize(start(FRIDAY.plusDays(1)), start(FRIDAY.plusDays(2))),
                "250", 1, 0, 0);
    }

    @Test
    void allTimeReportAndAdminDashboardExposeTheSameProfitSummary() throws Exception {
        completionWithDeposit();
        completedRepair("UNPRICED", null, start(MONDAY), start(FRIDAY));
        completedRepair("NO-PART", "200", start(MONDAY), start(FRIDAY));
        var adminSession = session(ADMIN, "ADMIN");

        String report = http.perform(get("/api/reports").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repairProfitSummary.repairProfit").value(1800.0))
                .andExpect(jsonPath("$.repairProfitSummary.calculatedRepairs").value(2))
                .andExpect(jsonPath("$.repairProfitSummary.missingPriceRepairs").value(1))
                .andExpect(jsonPath("$.repairProfitSummary.noPartsRecordedRepairs").value(1))
                .andReturn().getResponse().getContentAsString();
        Object reportSummary = com.jayway.jsonpath.JsonPath.read(report, "$.repairProfitSummary");

        http.perform(get("/api/dashboard").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financialSnapshot.repairProfitSummary").value(reportSummary));
    }

    @Test
    void nonAdminStaffCannotReadFinancialSnapshotOrReports() throws Exception {
        completionWithDeposit();
        verifyNonAdmin("profit-test-technician", "TECHNICIAN");
        verifyNonAdmin("profit-test-front-desk", "FRONT_DESK");
        verifyNonAdmin("profit-test-combined", "TECHNICIAN", "FRONT_DESK");
    }

    private void verifyNonAdmin(String username, String... roles) throws Exception {
        createStaff(username, roles);
        var staff = session(username, roles);

        http.perform(get("/api/dashboard").session(staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financialSnapshot").doesNotExist())
                .andExpect(jsonPath("$.financialSnapshot.repairProfitSummary").doesNotExist());
        http.perform(get("/api/reports").session(staff))
                .andExpect(status().isForbidden());
    }

    private ResultActions reportBetween(LocalDate start, LocalDate end) throws Exception {
        return http.perform(get("/api/reports").param("startDate", start.toString())
                .param("endDate", end.toString()).session(session(ADMIN, "ADMIN")))
                .andExpect(status().isOk());
    }

    private ReportResponse readReport(ResultActions result) {
        return jsonMapper.readValue(result.andReturn().getResponse().getContentAsByteArray(),
                ReportResponse.class);
    }

    private long completionWithDeposit() {
        long repair = completedRepair("MON-FRI", "2500", at(MONDAY, LocalTime.NOON),
                at(FRIDAY, LocalTime.NOON));
        part(repair, 2, "450");
        jdbc.update("""
                INSERT INTO public.payments (repair_job_id, recorded_by_id, amount, paid_at)
                VALUES (?, ?, 500, ?)
                """, repair, adminId, utc(at(MONDAY, LocalTime.NOON)));
        return repair;
    }

    private long createStaff(String username, String... roles) {
        return createNamedStaff(username, username, roles);
    }

    private long createNamedStaff(String username, String fullName, String... roles) {
        long user = jdbc.queryForObject("""
                INSERT INTO public.users (full_name, username, email, password_hash, email_verified)
                VALUES (?, ?, ?, 'fixture-not-used-for-password-login', true) RETURNING id
                """, Long.class, fullName, username, username + "@example.test");
        for (String role : roles) {
            assertThat(jdbc.update("""
                    INSERT INTO public.user_roles (user_id, role_id)
                    SELECT ?, id FROM public.roles WHERE name = ?
                    """, user, role)).isEqualTo(1);
        }
        return user;
    }

    private long completedRepair(String reference, String price, Instant received, Instant completed) {
        return completedRepair(reference, price, received, completed, null, adminId);
    }

    private long completedRepair(String reference, String price, Instant received, Instant completed,
            Long technicianId, long completedBy) {
        long repair = jdbc.queryForObject("""
                INSERT INTO public.repair_jobs (
                    repair_reference, tracking_code, device_id, created_by_id, assigned_technician_id,
                    reported_problem, service_type, status, agreed_price, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 'Fixture problem', 'HARDWARE_REPAIR', 'COMPLETED', ?, ?, ?)
                RETURNING id
                """, Long.class, "TEST-" + reference, "TRACK-" + reference, deviceId, adminId,
                technicianId, price == null ? null : new BigDecimal(price), utc(received), utc(completed));
        jdbc.update("""
                INSERT INTO public.repair_status_history (repair_job_id, changed_by_id, new_status, changed_at)
                VALUES (?, ?, 'RECEIVED', ?), (?, ?, 'COMPLETED', ?)
                """, repair, adminId, utc(received), repair, completedBy, utc(completed));
        return repair;
    }

    private void part(long repair, int quantity, String unitCost) {
        jdbc.update("""
                INSERT INTO public.repair_part_usage
                    (repair_job_id, recorded_by_id, part_name, quantity, unit_cost)
                VALUES (?, ?, 'Fixture part', ?, ?)
                """, repair, adminId, quantity, new BigDecimal(unitCost));
    }

    private static MockHttpSession session(String username, String... roles) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                username, null, Arrays.stream(roles)
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList()));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }

    private static Instant start(LocalDate date) {
        return at(date, LocalTime.MIDNIGHT);
    }

    private static Instant at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(MANILA).toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static void assertRepairProfit(List<RepairProfitService.RepairDetail> repairs,
            long id, String expected) {
        assertThat(repairs).filteredOn(repair -> repair.repairId() == id)
                .singleElement().satisfies(repair -> {
                    if (expected == null) {
                        assertThat(repair.repairProfit()).isNull();
                    } else {
                        assertThat(repair.repairProfit()).isEqualByComparingTo(expected);
                    }
                });
    }

    private static void assertSummary(RepairProfitService.Summary summary,
            String profit, long calculated, long missingPrice, long noParts) {
        if (profit == null) {
            assertThat(summary.repairProfit()).isNull();
        } else {
            assertThat(summary.repairProfit()).isEqualByComparingTo(profit);
        }
        assertThat(summary.calculatedRepairs()).isEqualTo(calculated);
        assertThat(summary.missingPriceRepairs()).isEqualTo(missingPrice);
        assertThat(summary.noPartsRecordedRepairs()).isEqualTo(noParts);
    }
}
