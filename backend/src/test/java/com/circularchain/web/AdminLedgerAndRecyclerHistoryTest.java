package com.circularchain.web;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Handover;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Material;
import com.circularchain.entity.PaymentMode;
import com.circularchain.entity.PaymentStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.security.JwtService;
import com.circularchain.service.HandoverService;
import com.circularchain.service.LotService;
import com.circularchain.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AdminLedgerAndRecyclerHistoryTest extends PostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private LotService lotService;
    @Autowired private HandoverService handoverService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CollectorRepository collectorRepository;
    @Autowired private RecyclerRepository recyclerRepository;
    @Autowired private MaterialRepository materialRepository;
    @Autowired private LedgerEntryRepository ledgerEntryRepository;
    @Autowired private HandoverRepository handoverRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private Collector collector;
    private Recycler recycler1;
    private Recycler recycler2;
    private Material pcb;
    private String adminToken;
    private String collectorToken;
    private String recycler1Token;
    private String recycler2Token;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        Account[] accounts = new Account[4];
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    collector = new Collector();
                    collector.setName("History Test Collector");
                    collector.setPhone("9876543290");
                    collector.setCity("Coimbatore");
                    collector.setDistrict("Coimbatore");
                    collector.setState("Tamil Nadu");
                    collector = collectorRepository.save(collector);

                    pcb = materialRepository.findByCode("PCB").orElseThrow();
                    recycler1 = recyclerRepository.save(recycler("9876500090", "TNPCB/HIST/1", pcb));
                    recycler2 = recyclerRepository.save(recycler("9876500091", "TNPCB/HIST/2", pcb));

                    accounts[0] = accountRepository.save(account("9000000090", Role.ADMIN, null, null));
                    accounts[1] = accountRepository.save(account("9876543290", Role.COLLECTOR, collector, null));
                    accounts[2] = accountRepository.save(account("9876500090", Role.RECYCLER, null, recycler1));
                    accounts[3] = accountRepository.save(account("9876500091", Role.RECYCLER, null, recycler2));
                });

        adminToken = jwtService.generate(accounts[0]);
        collectorToken = jwtService.generate(accounts[1]);
        recycler1Token = jwtService.generate(accounts[2]);
        recycler2Token = jwtService.generate(accounts[3]);
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private Recycler recycler(String phone, String authorizationNo, Material material) {
        Recycler r = new Recycler();
        r.setName("History Recyclers " + phone);
        r.setPhone(phone);
        r.setAuthorizationNo(authorizationNo);
        r.setCity("Coimbatore");
        r.setLatitude(new BigDecimal("11.050000"));
        r.setLongitude(new BigDecimal("77.000000"));
        r.setAuthorized(true);
        r.setActive(true);
        r.setReliability(new BigDecimal("0.900"));
        r.setMinQuantityKg(new BigDecimal("5"));
        r.setMaterials(List.of(new RecyclerMaterial(r, material, new BigDecimal("210.00"))));
        return r;
    }

    private Account account(String phone, Role role, Collector collector, Recycler recycler) {
        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash("not-used-in-this-test");
        account.setRole(role);
        account.setCollector(collector);
        account.setRecycler(recycler);
        account.setActive(true);
        return account;
    }

    private Long completedLotForRecycler1() {
        LotDtos.CreateLotRequest request = new LotDtos.CreateLotRequest(
                UUID.randomUUID(), pcb.getId(), new BigDecimal("12.00"),
                new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                null, "Admin/history API test lot", null, null);
        LotDtos.LotDetail created = lotService.create(request, collector.getId());
        lotService.selectRecycler(created.id(), recycler1.getId(), collector.getId());
        handoverService.accept(created.id(), recycler1.getId(), recycler1.getPhone());
        handoverService.submitHandover(created.id(), recycler1.getId(), recycler1.getPhone(),
                new RecyclerDtos.SubmitHandoverRequest(
                        new BigDecimal("12.00"), new BigDecimal("210.00"), PaymentMode.UPI, null));
        handoverService.confirmByCollector(created.id(), collector.getId(), collector.getPhone(),
                new LotDtos.ConfirmHandoverRequest(true, null));
        return created.id();
    }

    private String adjustmentBody(Long lotId, String amount, String reason, UUID requestId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("lotId", lotId);
        body.put("amount", new BigDecimal(amount));
        body.put("reason", reason);
        if (requestId != null) {
            body.put("requestId", requestId.toString());
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ------------------------------------------------------------------
    // authorization boundaries
    // ------------------------------------------------------------------

    @Test
    void adminAndRecyclerEndpointsEnforceAuthenticationAndRole() throws Exception {
        mockMvc.perform(get("/api/admin/audit")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/audit").header("Authorization", "Bearer " + collectorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(1L, "-10", "Not allowed", UUID.randomUUID())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/lots/1").header("Authorization", "Bearer " + collectorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/recycler/transactions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/recycler/transactions")
                        .header("Authorization", "Bearer " + collectorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/transactions")
                        .header("Authorization", "Bearer " + recycler1Token))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // admin ledger adjustment
    // ------------------------------------------------------------------

    @Test
    void ledgerAdjustmentValidatesAmountReasonAndRequestId() throws Exception {
        Long lotId = completedLotForRecycler1();
        long ledgerBefore = ledgerEntryRepository.count();

        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(lotId, "-10", "Missing request id", null)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(lotId, "0", "Zero amount", UUID.randomUUID())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(lotId, "-10", "x", UUID.randomUUID())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(lotId, "1000000000000.00", "Too large", UUID.randomUUID())))
                .andExpect(status().isBadRequest());

        assertThat(ledgerEntryRepository.count()).isEqualTo(ledgerBefore);
        assertThat(auditEventRepository.countByAction("LEDGER_ADJUSTMENT")).isZero();
    }

    @Test
    void ledgerAdjustmentIsAppendOnlyIdempotentAuditedAndVisibleInContext() throws Exception {
        Long lotId = completedLotForRecycler1();
        Long earningId = ledgerEntryRepository.findAll().get(0).getId();
        BigDecimal earningAmount = ledgerEntryRepository.findById(earningId).orElseThrow().getAmount();
        assertThat(ledgerEntryRepository.findAll()).hasSize(1);

        UUID requestId = UUID.randomUUID();
        String payload = adjustmentBody(lotId, "-25.50", "Moisture correction", requestId);

        MvcResult first = mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entryType").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.amount").value(-25.50))
                .andExpect(jsonPath("$.description").value("Adjustment for lot #" + lotId + ": Moisture correction"))
                .andReturn();
        long adjustmentId = objectMapper.readTree(first.getResponse().getContentAsString()).get("id").asLong();

        // A repeated submission with the same request id returns the same row
        // and does not append another financial record or audit event.
        MvcResult second = mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        long secondId = objectMapper.readTree(second.getResponse().getContentAsString()).get("id").asLong();

        assertThat(secondId).isEqualTo(adjustmentId);
        assertThat(ledgerEntryRepository.findAll()).hasSize(2);
        assertThat(ledgerEntryRepository.findById(earningId).orElseThrow().getAmount())
                .isEqualByComparingTo(earningAmount);
        assertThat(ledgerEntryRepository.findById(adjustmentId).orElseThrow().getEntryType())
                .isEqualTo(LedgerEntryType.ADJUSTMENT);
        assertThat(auditEventRepository.countByAction("LEDGER_ADJUSTMENT")).isEqualTo(1);

        // Reusing the same key for a different amount is refused.
        mockMvc.perform(post("/api/admin/ledger/adjustment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustmentBody(lotId, "-30.00", "Different amount", requestId)))
                .andExpect(status().isConflict());
        assertThat(ledgerEntryRepository.findAll()).hasSize(2);
        assertThat(auditEventRepository.countByAction("LEDGER_ADJUSTMENT")).isEqualTo(1);

        mockMvc.perform(get("/api/admin/audit")
                        .param("page", "0").param("size", "20")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").isNumber())
                .andExpect(jsonPath("$.items[0].action").value("LEDGER_ADJUSTMENT"))
                .andExpect(jsonPath("$.items[0].entityType").value("ledger_entry"))
                .andExpect(jsonPath("$.items[0].actorRole").value("ADMIN"));

        mockMvc.perform(get("/api/admin/lots/" + lotId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lot.id").value(lotId))
                .andExpect(jsonPath("$.lot.collectorName").value("History Test Collector"))
                .andExpect(jsonPath("$.lot.recyclerName").value(recycler1.getName()))
                .andExpect(jsonPath("$.ledgerEntries.length()").value(2))
                .andExpect(jsonPath("$.ledgerEntries[1].entryType").value("ADJUSTMENT"));
    }

    // ------------------------------------------------------------------
    // recycler payment and transaction history
    // ------------------------------------------------------------------

    @Test
    void recyclerTransactionsShowOwnRecordsOnlyAndDoNotExposePrivateCollectorFields() throws Exception {
        Long lotId = completedLotForRecycler1();
        Handover handover = handoverRepository.findByLotId(lotId).orElseThrow();
        handoverService.recordPayment(handover.getId(), recycler1.getId(), recycler1.getPhone(),
                new PaymentDtos.RecordPaymentRequest(
                        PaymentMode.UPI, PaymentStatus.PAID, "UPI-HIST-1", null, "Recorded by test"));

        mockMvc.perform(get("/api/recycler/transactions")
                        .header("Authorization", "Bearer " + recycler1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].lotId").value(lotId))
                .andExpect(jsonPath("$[0].handoverStatus").value("COMPLETED"))
                .andExpect(jsonPath("$[0].collectorName").value("History Test Collector"))
                .andExpect(jsonPath("$[0].totalAmount").value(2520.00))
                .andExpect(jsonPath("$[0].payment.status").value("PAID"))
                .andExpect(jsonPath("$[0].payment.mode").value("UPI"))
                .andExpect(jsonPath("$[0].payment.receiptConfirmed").value(false))
                .andExpect(jsonPath("$[0].collectorPhone").doesNotExist())
                .andExpect(jsonPath("$[0].address").doesNotExist());

        mockMvc.perform(get("/api/recycler/transactions")
                        .header("Authorization", "Bearer " + recycler2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
