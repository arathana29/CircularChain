package com.circularchain.web;

import com.circularchain.dto.LotDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Material;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.security.JwtService;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AdminOperationsSecurityTest extends PostgresIntegrationTest {

    private static final String TEST_MATERIAL_CODE = "QA_ADMIN_TEST";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LotService lotService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CollectorRepository collectorRepository;
    @Autowired private RecyclerRepository recyclerRepository;
    @Autowired private MaterialRepository materialRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private Account adminAccount;
    private Account collector1Account;
    private Account collector2Account;
    private Account recycler1Account;
    private Account recycler2Account;
    private Collector collector1;
    private Collector collector2;
    private Recycler recycler1;
    private Recycler recycler2;
    private Material pcb;
    private String adminToken;
    private String collector1Token;
    private String collector2Token;
    private String recycler1Token;
    private String recycler2Token;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            pcb = materialRepository.findByCode("PCB").orElseThrow();
            collector1 = collectorRepository.save(collector("9876543301", "Admin QA Collector One"));
            collector2 = collectorRepository.save(collector("9876543302", "Admin QA Collector Two"));
            recycler1 = recyclerRepository.save(recycler("9876500301", "TNPCB/QA/301"));
            recycler2 = recyclerRepository.save(recycler("9876500302", "TNPCB/QA/302"));

            adminAccount = accountRepository.save(account("9000000300", Role.ADMIN, null, null));
            collector1Account = accountRepository.save(account("9876543301", Role.COLLECTOR, collector1, null));
            collector2Account = accountRepository.save(account("9876543302", Role.COLLECTOR, collector2, null));
            recycler1Account = accountRepository.save(account("9876500301", Role.RECYCLER, null, recycler1));
            recycler2Account = accountRepository.save(account("9876500302", Role.RECYCLER, null, recycler2));
        });

        adminToken = jwtService.generate(adminAccount);
        collector1Token = jwtService.generate(collector1Account);
        collector2Token = jwtService.generate(collector2Account);
        recycler1Token = jwtService.generate(recycler1Account);
        recycler2Token = jwtService.generate(recycler2Account);
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
        jdbcTemplate.update("delete from material where code = ?", TEST_MATERIAL_CODE);
    }

    private Collector collector(String phone, String name) {
        Collector collector = new Collector();
        collector.setName(name);
        collector.setPhone(phone);
        collector.setCity("Coimbatore");
        collector.setDistrict("Coimbatore");
        collector.setState("Tamil Nadu");
        return collector;
    }

    private Recycler recycler(String phone, String authorizationNo) {
        Recycler recycler = new Recycler();
        recycler.setName("QA Recyclers " + phone);
        recycler.setPhone(phone);
        recycler.setAuthorizationNo(authorizationNo);
        recycler.setCity("Coimbatore");
        recycler.setLatitude(new BigDecimal("11.050000"));
        recycler.setLongitude(new BigDecimal("77.000000"));
        recycler.setAuthorized(true);
        recycler.setActive(true);
        recycler.setReliability(new BigDecimal("0.900"));
        recycler.setMinQuantityKg(new BigDecimal("5"));
        recycler.setMaterials(List.of(new RecyclerMaterial(recycler, pcb, new BigDecimal("210.00"))));
        return recycler;
    }

    private Account account(String phone, Role role, Collector collector, Recycler recycler) {
        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash(passwordEncoder.encode("123456"));
        account.setRole(role);
        account.setCollector(collector);
        account.setRecycler(recycler);
        account.setActive(true);
        return account;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String loginBob(String phone) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("phone", phone, "pin", "123456"))))
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    @Test
    void adminMutationsAreRestrictedToAuthenticatedAdmins() throws Exception {
        Map<String, Object> materialBody = new LinkedHashMap<>();
        materialBody.put("code", "QA_BLOCKED");
        materialBody.put("name", "Blocked material");
        materialBody.put("active", true);

        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/users/" + collector1Account.getId() + "/active")
                        .param("active", "false"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/materials")
                        .contentType(MediaType.APPLICATION_JSON).content(json(materialBody)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/prices")
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                .andExpect(status().isUnauthorized());

        for (String token : List.of(collector1Token, recycler1Token)) {
            mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/admin/users/" + collector1Account.getId() + "/active")
                            .param("active", "false")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/materials")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(json(materialBody)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/admin/materials/" + pcb.getId())
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", false))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/prices")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/recycler/lots").header("Authorization", "Bearer " + collector1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/lots").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/transactions").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/lots").header("Authorization", "Bearer " + recycler1Token))
                .andExpect(status().isOk());
        assertThat(materialRepository.findByCode("QA_BLOCKED")).isEmpty();
    }

    @Test
    void deactivationRevokesTokensAndSelfDeactivationIsBlocked() throws Exception {
        JsonNode login = objectMapper.readTree(loginBob("9876543301"));
        String freshCollectorToken = login.get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + freshCollectorToken))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/users/" + collector1Account.getId() + "/active")
                        .param("active", "false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // Existing access token is revoked immediately.
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + freshCollectorToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/lots").header("Authorization", "Bearer " + freshCollectorToken))
                .andExpect(status().isUnauthorized());
        // Login is blocked while the account is inactive.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("phone", "9876543301", "pin", "123456"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/admin/users/" + collector1Account.getId() + "/active")
                        .param("active", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("phone", "9876543301", "pin", "123456"))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/users/" + adminAccount.getId() + "/active")
                        .param("active", "false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertThat(auditEventRepository.countByAction("ACCOUNT_DEACTIVATED")).isEqualTo(1);
        assertThat(auditEventRepository.countByAction("ACCOUNT_ACTIVATED")).isEqualTo(1);
    }

    @Test
    void materialAndPriceValidationErrorsAreRejectedAndValidChangesAreAudited() throws Exception {
        Map<String, Object> invalidMaterial = new LinkedHashMap<>();
        invalidMaterial.put("code", "bad code");
        invalidMaterial.put("name", "Bad code material");
        mockMvc.perform(post("/api/admin/materials")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(invalidMaterial)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        Map<String, Object> duplicateMaterial = new LinkedHashMap<>();
        duplicateMaterial.put("code", "PCB");
        duplicateMaterial.put("name", "Duplicate PCB");
        mockMvc.perform(post("/api/admin/materials")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(duplicateMaterial)))
                .andExpect(status().isConflict());

        Map<String, Object> validMaterial = new LinkedHashMap<>();
        validMaterial.put("code", TEST_MATERIAL_CODE);
        validMaterial.put("name", "QA Admin Material");
        validMaterial.put("description", "Isolated QA test material");
        validMaterial.put("active", true);
        MvcResult created = mockMvc.perform(post("/api/admin/materials")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(validMaterial)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(TEST_MATERIAL_CODE))
                .andExpect(jsonPath("$.name").value("QA Admin Material"))
                .andReturn();
        long materialId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Blank update name is rejected; partial active update keeps the name.
        mockMvc.perform(put("/api/admin/materials/" + materialId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "   "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/materials/" + materialId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "QA Admin Material Edited"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("QA Admin Material Edited"));
        mockMvc.perform(put("/api/admin/materials/" + materialId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.name").value("QA Admin Material Edited"));

        mockMvc.perform(put("/api/admin/materials/" + materialId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", true))))
                .andExpect(status().isOk());

        LocalDate today = LocalDate.now();
        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(materialId, "-1", today.toString(), "QA source"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(materialId, "0", today.toString(), "QA source"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(materialId, "100", today.plusDays(1).toString(), "QA source"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(materialId, "100", today.toString(), "   "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(999999L, "100", today.toString(), "QA source"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/admin/prices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(priceBody(materialId, "123.45", today.toString(), "QA isolated source"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.materialCode").value(TEST_MATERIAL_CODE))
                .andExpect(jsonPath("$.pricePerKg").value(123.45))
                .andExpect(jsonPath("$.kind").value("SOURCED"));

        mockMvc.perform(get("/api/admin/prices").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records[0].materialCode").value(TEST_MATERIAL_CODE))
                .andExpect(jsonPath("$.records[0].source").value("QA isolated source"));

        assertThat(auditEventRepository.countByAction("MATERIAL_CREATED")).isEqualTo(1);
        assertThat(auditEventRepository.countByAction("MATERIAL_UPDATED")).isEqualTo(3);
        assertThat(auditEventRepository.countByAction("PRICE_RECORD_CREATED")).isEqualTo(1);
    }

    private Map<String, Object> priceBody(Long materialId, String price, String date, String source) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("materialId", materialId);
        body.put("pricePerKg", new BigDecimal(price));
        body.put("location", "Coimbatore");
        body.put("kind", "SOURCED");
        body.put("source", source);
        body.put("sourceDate", date);
        return body;
    }

    @Test
    void crossUserCollectorAndRecyclerAccessIsDenied() throws Exception {
        LotDtos.CreateLotRequest request = new LotDtos.CreateLotRequest(
                UUID.randomUUID(), pcb.getId(), new BigDecimal("12.00"),
                new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                null, "Admin security test lot", null, null);
        LotDtos.LotDetail created = lotService.create(request, collector1.getId());
        lotService.selectRecycler(created.id(), recycler1.getId(), collector1.getId());

        mockMvc.perform(get("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collector1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id()));
        // Another collector gets 404, not a private-resource disclosure.
        mockMvc.perform(get("/api/lots/" + created.id())
                        .header("Authorization", "Bearer " + collector2Token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/lots/" + created.id() + "/journey")
                        .header("Authorization", "Bearer " + collector2Token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/ledger").header("Authorization", "Bearer " + collector2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/recycler/lots/" + created.id())
                        .header("Authorization", "Bearer " + recycler1Token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/recycler/lots/" + created.id())
                        .header("Authorization", "Bearer " + recycler2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/recycler/lots/" + created.id() + "/accept")
                        .header("Authorization", "Bearer " + recycler2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/recycler/lots/" + created.id() + "/reject")
                        .header("Authorization", "Bearer " + recycler2Token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("reason", "not mine"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/recycler/lots/" + created.id() + "/offer")
                        .header("Authorization", "Bearer " + recycler2Token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("pricePerKg", 200))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recycler/lots").header("Authorization", "Bearer " + recycler2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/recycler/transactions").header("Authorization", "Bearer " + recycler2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
