package com.circularchain.web;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.AiPrediction;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.PaymentMode;
import com.circularchain.entity.PaymentStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.AiPredictionRepository;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotEditHistoryRepository;
import com.circularchain.repository.LotEventRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.security.JwtService;
import com.circularchain.service.HandoverService;
import com.circularchain.service.LotService;
import com.circularchain.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class LotEditRegressionTest extends PostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private LotService lotService;
    @Autowired private HandoverService handoverService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CollectorRepository collectorRepository;
    @Autowired private RecyclerRepository recyclerRepository;
    @Autowired private MaterialRepository materialRepository;
    @Autowired private LotRepository lotRepository;
    @Autowired private LotEditHistoryRepository editHistoryRepository;
    @Autowired private LotEventRepository lotEventRepository;
    @Autowired private RecyclerOfferRepository offerRepository;
    @Autowired private HandoverRepository handoverRepository;
    @Autowired private LedgerEntryRepository ledgerEntryRepository;
    @Autowired private AiPredictionRepository predictionRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private Collector collector;
    private Collector otherCollector;
    private Recycler recycler;
    private Material pcb;
    private Material cable;
    private Account collectorAccount;
    private Account otherCollectorAccount;
    private String collectorToken;
    private String otherCollectorToken;
    private String recyclerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        Account[] accounts = new Account[4];
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    collector = collectorRepository.save(collector("9876543210", "Edit Owner"));
                    otherCollector = collectorRepository.save(collector("9876543211", "Other Collector"));
                    pcb = materialRepository.findByCode("PCB").orElseThrow();
                    cable = materialRepository.findByCode("CABLE").orElseThrow();
                    recycler = recyclerRepository.save(recycler("9876500001", "TNPCB/EDIT/1", pcb, cable));

                    collectorAccount = accountRepository.save(account("9876543210", Role.COLLECTOR, collector, null));
                    otherCollectorAccount = accountRepository.save(account("9876543211", Role.COLLECTOR, otherCollector, null));
                    accounts[0] = collectorAccount;
                    accounts[1] = otherCollectorAccount;
                    accounts[2] = accountRepository.save(account("9876500001", Role.RECYCLER, null, recycler));
                    accounts[3] = accountRepository.save(account("9000000091", Role.ADMIN, null, null));
                });
        collectorToken = jwtService.generate(accounts[0]);
        otherCollectorToken = jwtService.generate(accounts[1]);
        recyclerToken = jwtService.generate(accounts[2]);
        adminToken = jwtService.generate(accounts[3]);
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private Collector collector(String phone, String name) {
        Collector c = new Collector();
        c.setName(name);
        c.setPhone(phone);
        c.setCity("Coimbatore");
        c.setDistrict("Coimbatore");
        c.setState("Tamil Nadu");
        return c;
    }

    private Recycler recycler(String phone, String authorizationNo, Material... materials) {
        Recycler r = new Recycler();
        r.setName("Edit Test Recyclers " + phone);
        r.setPhone(phone);
        r.setAuthorizationNo(authorizationNo);
        r.setCity("Coimbatore");
        r.setLatitude(new BigDecimal("11.050000"));
        r.setLongitude(new BigDecimal("77.000000"));
        r.setAuthorized(true);
        r.setActive(true);
        r.setReliability(new BigDecimal("0.900"));
        r.setMinQuantityKg(new BigDecimal("5"));
        r.setMaterials(java.util.Arrays.stream(materials)
                .map(material -> new RecyclerMaterial(r, material,
                        new BigDecimal("210.00")))
                .toList());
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

    private LotDtos.LotDetail createLot() {
        LotDtos.CreateLotRequest request = new LotDtos.CreateLotRequest(
                UUID.randomUUID(), pcb.getId(), new BigDecimal("12.00"),
                new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                null, "Original notes", "PCB", new BigDecimal("0.9100"));
        return lotService.create(request, collector.getId(), collectorAccount.getId());
    }

    private Map<String, Object> editBody(LotDtos.LotDetail lot, String materialId, String weight,
                                         String city, String reason, int expectedVersion,
                                         UUID requestId, Boolean confirmMaterialChange) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("materialId", Long.parseLong(materialId));
        body.put("estimatedWeightKg", new BigDecimal(weight));
        body.put("latitude", new BigDecimal("11.0168"));
        body.put("longitude", new BigDecimal("76.9558"));
        body.put("address", "Kuniyamuthur");
        body.put("city", city);
        body.put("district", "Coimbatore");
        body.put("state", "Tamil Nadu");
        body.put("notes", "Original notes");
        if (reason != null) body.put("reason", reason);
        body.put("expectedVersion", expectedVersion);
        if (requestId != null) body.put("requestId", requestId.toString());
        if (confirmMaterialChange != null) body.put("confirmMaterialChange", confirmMaterialChange);
        return body;
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    // ------------------------------------------------------------------
    // owner edit, history, audit and AI preservation
    // ------------------------------------------------------------------

    @Test
    void ownerCanEditEligibleLotAndHistoryAuditAndAiArePreserved() throws Exception {
        LotDtos.LotDetail created = createLot();
        Long itemId = created.items().get(0).id();
        lotService.verifyMaterial(created.id(), itemId, collector.getId(), collector.getPhone());
        AiPrediction original = predictionRepository.findByLotItemIdOrderByCreatedAtDesc(itemId).get(0);
        Lot storedBefore = lotRepository.findById(created.id()).orElseThrow();
        long eventsBefore = lotEventRepository.count();

        UUID requestId = UUID.randomUUID();
        Map<String, Object> body = editBody(created, cable.getId().toString(), "14.50",
                "Erode", "Re-weighed and corrected material", 0, requestId, true);
        body.put("district", "Erode");
        body.put("address", "New Street");
        body.put("notes", "Updated note");
        body.put("latitude", new BigDecimal("11.100000"));
        body.put("longitude", new BigDecimal("77.100000"));

        MvcResult result = mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SYNCED"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.editVersion").value(1))
                .andExpect(jsonPath("$.editHistory.length()").value(1))
                .andExpect(jsonPath("$.editHistory[0].actorRole").value("COLLECTOR"))
                .andExpect(jsonPath("$.editHistory[0].reason").value("Re-weighed and corrected material"))
                .andExpect(jsonPath("$.items[0].materialCode").value("CABLE"))
                .andExpect(jsonPath("$.items[0].verified").value(true))
                .andExpect(jsonPath("$.items[0].predictedLabel").value("PCB"))
                .andExpect(jsonPath("$.items[0].predictedConfidence").value(0.9100))
                .andReturn();

        JsonNode response = body(result);
        assertThat(response.at("/editHistory/0/before/materialCode").asText()).isEqualTo("PCB");
        assertThat(response.at("/editHistory/0/after/materialCode").asText()).isEqualTo("CABLE");
        assertThat(response.at("/editHistory/0/before/estimatedWeightKg").decimalValue())
                .isEqualByComparingTo("12.00");
        assertThat(response.at("/editHistory/0/after/estimatedWeightKg").decimalValue())
                .isEqualByComparingTo("14.50");
        assertThat(response.at("/editHistory/0/before/city").asText()).isEqualTo("Coimbatore");
        assertThat(response.at("/editHistory/0/after/city").asText()).isEqualTo("Erode");
        assertThat(response.at("/editHistory/0/after/notes").asText()).isEqualTo("Updated note");

        Lot stored = lotRepository.findById(created.id()).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("14.50");
        assertThat(stored.getCity()).isEqualTo("Erode");
        assertThat(stored.getEditVersion()).isEqualTo(1);
        assertThat(stored.getClientUuid()).isEqualTo(storedBefore.getClientUuid());
        assertThat(stored.getCreatedAt()).isEqualTo(storedBefore.getCreatedAt());
        assertThat(stored.getCollector().getId()).isEqualTo(collector.getId());
        Long storedMaterialId = jdbcTemplate.queryForObject(
                "select material_id from lot_item where lot_id = ?", Long.class, created.id());
        assertThat(storedMaterialId).isEqualTo(cable.getId());
        assertThat(stored.getPhotoPath()).isEqualTo(storedBefore.getPhotoPath());

        assertThat(editHistoryRepository.findAll()).hasSize(1);
        var history = editHistoryRepository.findAll().get(0);
        assertThat(history.getActorAccountId()).isEqualTo(collectorAccount.getId());
        assertThat(history.getActorPhone()).isEqualTo("9876543210");
        assertThat(history.getActorRole()).isEqualTo("COLLECTOR");
        assertThat(history.getRequestId()).isEqualTo(requestId);

        assertThat(lotEventRepository.count()).isEqualTo(eventsBefore + 1);
        assertThat(jdbcTemplate.queryForObject(
                "select note from lot_event where lot_id = ? order by id desc limit 1",
                String.class, created.id())).isEqualTo("Collector edited the lot details");
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select actor_account_id from audit_event where action = 'LOT_EDITED'",
                Long.class)).isEqualTo(collectorAccount.getId());
        assertThat(jdbcTemplate.queryForObject(
                "select metadata from audit_event where action = 'LOT_EDITED'",
                String.class)).contains("lot=" + created.id()).contains("materialId")
                .contains("request=" + requestId);

        // Original AI suggestion stays intact and the explicit human change adds
        // a correction row. No prediction or confidence was rewritten.
        List<AiPrediction> predictions = predictionRepository.findByLotItemIdOrderByCreatedAtDesc(itemId);
        assertThat(predictions).hasSize(2);
        AiPrediction preserved = predictionRepository.findById(original.getId()).orElseThrow();
        assertThat(preserved.getLabel()).isEqualTo(original.getLabel());
        assertThat(preserved.getConfidence()).isEqualByComparingTo(original.getConfidence());
        assertThat(preserved.getSource()).isEqualTo(original.getSource());
        assertThat(predictions).anyMatch(p -> p.getSource().equals("HUMAN_CORRECTION")
                && p.getLabel().equals("Cable"));

        // Same request id and same payload: no duplicate row, event or audit.
        MvcResult replay = mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editVersion").value(1))
                .andExpect(jsonPath("$.editHistory.length()").value(1))
                .andReturn();
        assertThat(body(replay).at("/editHistory/0/id").asLong()).isEqualTo(history.getId());
        assertThat(editHistoryRepository.count()).isEqualTo(1);
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isEqualTo(1);
        assertThat(lotEventRepository.count()).isEqualTo(eventsBefore + 1);

        // Same request id with different data is a conflict, not an overwrite.
        Map<String, Object> changedReplay = editBody(created, cable.getId().toString(), "15.00",
                "Erode", "Re-weighed and corrected material", 0, requestId, true);
        changedReplay.put("district", "Erode");
        changedReplay.put("address", "New Street");
        changedReplay.put("notes", "Updated note");
        changedReplay.put("latitude", new BigDecimal("11.100000"));
        changedReplay.put("longitude", new BigDecimal("77.100000"));
        mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(changedReplay)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EDIT_REQUEST_CONFLICT"));
        assertThat(editHistoryRepository.count()).isEqualTo(1);

        // Edit history is append-only at the database level.
        assertThatThrownBy(() -> jdbcTemplate.update(
                "update lot_edit_history set reason = 'tampered' where id = ?", history.getId()))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "delete from lot_edit_history where id = ?", history.getId()))
                .hasMessageContaining("append-only");
    }

    @Test
    void materialChangeWithoutExplicitConfirmationIsRejected() throws Exception {
        LotDtos.LotDetail created = createLot();
        Map<String, Object> body = editBody(created, cable.getId().toString(), "12.00",
                "Coimbatore", "Wrong material", 0, UUID.randomUUID(), false);

        mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MATERIAL_CONFIRMATION_REQUIRED"));

        Lot stored = lotRepository.findById(created.id()).orElseThrow();
        Long storedMaterialId = jdbcTemplate.queryForObject(
                "select material_id from lot_item where lot_id = ?", Long.class, created.id());
        assertThat(storedMaterialId).isEqualTo(pcb.getId());
        assertThat(stored.getEditVersion()).isZero();
        assertThat(editHistoryRepository.count()).isZero();
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isZero();
    }

    // ------------------------------------------------------------------
    // authorization and ownership
    // ------------------------------------------------------------------

    @Test
    void onlyTheOwnerCollectorCanUseTheEditEndpoint() throws Exception {
        LotDtos.LotDetail created = createLot();
        Map<String, Object> body = editBody(created, pcb.getId().toString(), "13.00",
                "Coimbatore", null, 0, UUID.randomUUID(), false);

        mockMvc.perform(put("/api/lots/" + created.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + otherCollectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + recyclerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isForbidden());

        Lot stored = lotRepository.findById(created.id()).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("12.00");
        assertThat(stored.getEditVersion()).isZero();
        assertThat(editHistoryRepository.count()).isZero();
        assertThat(otherCollectorAccount.getId()).isNotEqualTo(collectorAccount.getId());
    }

    // ------------------------------------------------------------------
    // ineligible states and activity
    // ------------------------------------------------------------------

    @Test
    void editingMatchedLotOrLotWithOffersIsRejected() throws Exception {
        LotDtos.LotDetail matched = createLot();
        lotService.selectRecycler(matched.id(), recycler.getId(), collector.getId());
        Map<String, Object> matchedBody = editBody(matched, pcb.getId().toString(), "13.00",
                "Coimbatore", "Try to edit", 0, UUID.randomUUID(), false);

        mockMvc.perform(put("/api/lots/" + matched.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(matchedBody)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOT_NOT_EDITABLE"));

        // Selection plus an offer, then cancellation returns status to SYNCED.
        // The old offer and MATCHED journey event must still block editing.
        handoverService.offer(matched.id(), recycler.getId(),
                new RecyclerDtos.OfferRequest(new BigDecimal("205.00"), "Existing offer"));
        lotService.cancelSelection(matched.id(), collector.getId());
        assertThat(lotRepository.findById(matched.id()).orElseThrow().getStatus())
                .isEqualTo(LotStatus.SYNCED);
        assertThat(offerRepository.existsByLotId(matched.id())).isTrue();

        Map<String, Object> afterCancel = editBody(matched, pcb.getId().toString(), "13.00",
                "Coimbatore", "Try after cancellation", 0, UUID.randomUUID(), false);
        mockMvc.perform(put("/api/lots/" + matched.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(afterCancel)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOT_NOT_EDITABLE"));

        Lot stored = lotRepository.findById(matched.id()).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("12.00");
        assertThat(stored.getEditVersion()).isZero();
        assertThat(editHistoryRepository.count()).isZero();
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isZero();
    }

    @Test
    void editingLotWithHandoverOrFinancialRecordsIsRejectedAtEveryStage() throws Exception {
        LotDtos.LotDetail lot = createLot();
        lotService.selectRecycler(lot.id(), recycler.getId(), collector.getId());
        handoverService.accept(lot.id(), recycler.getId(), recycler.getPhone());

        // HANDED_OVER
        expectEditConflict(lot.id());
        assertUnchanged(lot.id());

        handoverService.submitHandover(lot.id(), recycler.getId(), recycler.getPhone(),
                new RecyclerDtos.SubmitHandoverRequest(new BigDecimal("12.00"),
                        new BigDecimal("210.00"), PaymentMode.UPI, null));

        // PENDING_CONFIRMATION with a handover row
        expectEditConflict(lot.id());
        assertUnchanged(lot.id());

        handoverService.confirmByCollector(lot.id(), collector.getId(), collector.getPhone(),
                new LotDtos.ConfirmHandoverRequest(true, null));

        // COMPLETED with ledger EARNING row
        expectEditConflict(lot.id());
        assertUnchanged(lot.id());

        Long handoverId = handoverRepository.findByLotId(lot.id()).orElseThrow().getId();
        handoverService.recordPayment(handoverId, recycler.getId(), recycler.getPhone(),
                new PaymentDtos.RecordPaymentRequest(PaymentMode.UPI, PaymentStatus.PAID,
                        "EDIT-TEST-REF", new BigDecimal("2520.00"), null));

        // COMPLETED with ledger and payment records
        expectEditConflict(lot.id());
        assertUnchanged(lot.id());

        // Also prove the guard itself blocks a handover/ledger row even if the
        // status were somehow SYNCED (defence in depth, isolated test data).
        Lot statusTampered = lotRepository.findById(lot.id()).orElseThrow();
        statusTampered.setStatus(LotStatus.SYNCED);
        lotRepository.save(statusTampered);
        expectEditConflict(lot.id());
        assertThat(ledgerEntryRepository.existsByLotId(lot.id())).isTrue();
        assertThat(editHistoryRepository.count()).isZero();
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isZero();
    }

    private void expectEditConflict(Long lotId) throws Exception {
        Lot current = lotRepository.findById(lotId).orElseThrow();
        Map<String, Object> body = editBody(null, pcb.getId().toString(), "13.00",
                "Coimbatore", "Blocked edit", current.getEditVersion(), UUID.randomUUID(), false);
        mockMvc.perform(put("/api/lots/" + lotId)
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOT_NOT_EDITABLE"));
    }

    private void assertUnchanged(Long lotId) {
        Lot stored = lotRepository.findById(lotId).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("12.00");
        assertThat(stored.getEditVersion()).isZero();
    }

    // ------------------------------------------------------------------
    // validation
    // ------------------------------------------------------------------

    @Test
    void invalidMaterialAndQuantityValuesAreRejected() throws Exception {
        LotDtos.LotDetail lot = createLot();
        List<Map<String, Object>> invalidBodies = new java.util.ArrayList<>();
        invalidBodies.add(editBody(lot, "999999", "12.00", "Coimbatore", null, 0, UUID.randomUUID(), false));
        invalidBodies.add(editBody(lot, pcb.getId().toString(), "0", "Coimbatore", null, 0, UUID.randomUUID(), false));
        invalidBodies.add(editBody(lot, pcb.getId().toString(), "0.05", "Coimbatore", null, 0, UUID.randomUUID(), false));
        invalidBodies.add(editBody(lot, pcb.getId().toString(), "5000.01", "Coimbatore", null, 0, UUID.randomUUID(), false));

        Map<String, Object> badLatitude = editBody(lot, pcb.getId().toString(), "12.00",
                "Coimbatore", null, 0, UUID.randomUUID(), false);
        badLatitude.put("latitude", new BigDecimal("91.000000"));
        invalidBodies.add(badLatitude);

        Map<String, Object> badLongitude = editBody(lot, pcb.getId().toString(), "12.00",
                "Coimbatore", null, 0, UUID.randomUUID(), false);
        badLongitude.put("longitude", new BigDecimal("181.000000"));
        invalidBodies.add(badLongitude);

        Map<String, Object> longNotes = editBody(lot, pcb.getId().toString(), "12.00",
                "Coimbatore", null, 0, UUID.randomUUID(), false);
        longNotes.put("notes", "x".repeat(501));
        invalidBodies.add(longNotes);

        Map<String, Object> missingRequest = editBody(lot, pcb.getId().toString(), "12.00",
                "Coimbatore", null, 0, null, false);
        invalidBodies.add(missingRequest);

        Map<String, Object> missingVersion = editBody(lot, pcb.getId().toString(), "12.00",
                "Coimbatore", null, 0, UUID.randomUUID(), false);
        missingVersion.remove("expectedVersion");
        invalidBodies.add(missingVersion);

        for (Map<String, Object> body : invalidBodies) {
            mockMvc.perform(put("/api/lots/" + lot.id())
                            .header("Authorization", "Bearer " + collectorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(body)))
                    .andExpect(status().isBadRequest());
        }

        Lot stored = lotRepository.findById(lot.id()).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("12.00");
        assertThat(stored.getEditVersion()).isZero();
        assertThat(editHistoryRepository.count()).isZero();
    }

    @Test
    void inactiveMaterialIsRejected() throws Exception {
        LotDtos.LotDetail lot = createLot();
        cable.setActive(false);
        materialRepository.save(cable);
        try {
            Map<String, Object> body = editBody(lot, cable.getId().toString(), "12.00",
                    "Coimbatore", "Inactive material", 0, UUID.randomUUID(), true);
            mockMvc.perform(put("/api/lots/" + lot.id())
                            .header("Authorization", "Bearer " + collectorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(body)))
                    .andExpect(status().isBadRequest());
            assertThat(editHistoryRepository.count()).isZero();
            assertThat(lotRepository.findById(lot.id()).orElseThrow().getEditVersion()).isZero();
        } finally {
            cable.setActive(true);
            materialRepository.save(cable);
        }
    }

    @Test
    void staleVersionIsRejectedWithoutOverwrite() throws Exception {
        LotDtos.LotDetail lot = createLot();
        UUID firstId = UUID.randomUUID();
        mockMvc.perform(put("/api/lots/" + lot.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(editBody(lot, pcb.getId().toString(), "13.00",
                                "Coimbatore", null, 0, firstId, false))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/lots/" + lot.id())
                        .header("Authorization", "Bearer " + collectorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(editBody(lot, pcb.getId().toString(), "14.00",
                                "Coimbatore", null, 0, UUID.randomUUID(), false))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_LOT_VERSION"));

        Lot stored = lotRepository.findById(lot.id()).orElseThrow();
        assertThat(stored.getEstimatedWeightKg()).isEqualByComparingTo("13.00");
        assertThat(stored.getEditVersion()).isEqualTo(1);
        assertThat(editHistoryRepository.count()).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // concurrency
    // ------------------------------------------------------------------

    @Test
    void concurrentEditsCannotSilentlyOverwriteEachOther() throws Exception {
        LotDtos.LotDetail lot = createLot();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger stale = new AtomicInteger();

        for (String weight : List.of("15.00", "16.00")) {
            pool.submit(() -> {
                try {
                    start.await();
                    LotDtos.EditLotRequest request = new LotDtos.EditLotRequest(
                            pcb.getId(), new BigDecimal(weight),
                            new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                            "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                            "Original notes", "Concurrent edit", 0, UUID.randomUUID(), false);
                    lotService.edit(lot.id(), request, collector.getId(),
                            collectorAccount.getId(), collector.getPhone());
                    success.incrementAndGet();
                } catch (ApiException ex) {
                    if ("STALE_LOT_VERSION".equals(ex.getCode())) {
                        stale.incrementAndGet();
                    }
                } catch (Exception unexpected) {
                    throw new RuntimeException(unexpected);
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(success.get()).isEqualTo(1);
        assertThat(stale.get()).isEqualTo(1);
        Lot stored = lotRepository.findById(lot.id()).orElseThrow();
        assertThat(stored.getEditVersion()).isEqualTo(1);
        assertThat(editHistoryRepository.count()).isEqualTo(1);
        assertThat(editHistoryRepository.findAll().get(0).getAfterValues())
                .contains(stored.getEstimatedWeightKg().toPlainString());
        assertThat(auditEventRepository.countByAction("LOT_EDITED")).isEqualTo(1);
        assertThat(lotEventRepository.findAll().stream()
                .filter(event -> "Collector edited the lot details".equals(event.getNote()))
                .count()).isEqualTo(1);
    }
}
