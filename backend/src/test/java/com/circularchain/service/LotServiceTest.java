package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.MatchDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.support.PostgresIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LotServiceTest extends PostgresIntegrationTest {

    @Autowired
    private LotService lotService;
    @Autowired
    private MatchingService matchingService;
    @Autowired
    private CollectorRepository collectorRepository;
    @Autowired
    private RecyclerRepository recyclerRepository;
    @Autowired
    private MaterialRepository materialRepository;
    @Autowired
    private LotRepository lotRepository;

    private Collector collector;
    private Collector otherCollector;
    private Recycler recycler;
    private Material pcb;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        // One transaction keeps the reference material managed while the
        // recycler and its buying prices are persisted.
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    collector = collectorRepository.save(collector("9876543210", "Murugan"));
                    otherCollector = collectorRepository.save(collector("9876543211", "Selvi"));

                    pcb = materialRepository.findByCode("PCB").orElseThrow();

                    recycler = new Recycler();
                    recycler.setName("GreenLoop E-Recyclers");
                    recycler.setPhone("9876500001");
                    recycler.setAuthorizationNo("TNPCB/TEST/1");
                    recycler.setCity("Coimbatore");
                    recycler.setLatitude(new BigDecimal("11.050000"));
                    recycler.setLongitude(new BigDecimal("77.000000"));
                    recycler.setAuthorized(true);
                    recycler.setActive(true);
                    recycler.setReliability(new BigDecimal("0.900"));
                    recycler.setMinQuantityKg(new BigDecimal("5"));
                    recycler.setMaterials(List.of(
                            new RecyclerMaterial(recycler, pcb, new BigDecimal("210.00"))));
                    recycler = recyclerRepository.save(recycler);
                });

        pcb = materialRepository.findByCode("PCB").orElseThrow();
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

    private LotDtos.CreateLotRequest request(UUID uuid, BigDecimal weight) {
        return new LotDtos.CreateLotRequest(uuid, pcb.getId(), weight,
                new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                null, "Test lot", null, null);
    }

    @Test
    void createLotStoresMaterialWeightAndJourneyEvent() {
        UUID uuid = UUID.randomUUID();
        LotDtos.LotDetail created = lotService.create(request(uuid, new BigDecimal("12.5")), collector.getId());

        assertThat(created.id()).isNotNull();
        assertThat(created.status()).isEqualTo("SYNCED");
        assertThat(created.estimatedWeightKg()).isEqualByComparingTo("12.50");
        assertThat(created.items()).hasSize(1);
        assertThat(created.journey()).extracting(LotDtos.JourneyView::status).containsExactly("SYNCED");
    }

    @Test
    void duplicateClientUuidReturnsTheSameLot() {
        UUID uuid = UUID.randomUUID();
        LotDtos.LotDetail first = lotService.create(request(uuid, new BigDecimal("10")), collector.getId());
        LotDtos.LotDetail second = lotService.create(request(uuid, new BigDecimal("10")), collector.getId());

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(lotRepository.count()).isEqualTo(1);
    }

    @Test
    void collectorCannotReadAnotherCollectorsLot() {
        LotDtos.LotDetail created = lotService.create(
                request(UUID.randomUUID(), new BigDecimal("8")), collector.getId());

        assertThatThrownBy(() -> lotService.getForCollector(created.id(), otherCollector.getId()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void unverifiedRecyclerCannotBeSelected() {
        recycler.setAuthorized(false);
        recyclerRepository.save(recycler);

        LotDtos.LotDetail created = lotService.create(
                request(UUID.randomUUID(), new BigDecimal("8")), collector.getId());

        assertThatThrownBy(() -> lotService.selectRecycler(created.id(), recycler.getId(), collector.getId()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not available");
    }

    @Test
    void selectingRecyclerMovesLotToMatchedAndRecordsJourney() {
        LotDtos.LotDetail created = lotService.create(
                request(UUID.randomUUID(), new BigDecimal("12")), collector.getId());

        LotDtos.LotDetail matched = lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());

        assertThat(matched.status()).isEqualTo("MATCHED");
        assertThat(matched.selectedRecycler()).isNotNull();
        assertThat(matched.selectedRecycler().id()).isEqualTo(recycler.getId());
        assertThat(matched.journey()).extracting(LotDtos.JourneyView::status)
                .containsExactly("SYNCED", "MATCHED");
    }

    @Test
    void matchingReturnsRankedEligibleRecyclersOnly() {
        LotDtos.LotDetail created = lotService.create(
                request(UUID.randomUUID(), new BigDecimal("12")), collector.getId());

        MatchDtos.MatchesResponse response = matchingService.matches(created.id(), collector.getId());

        assertThat(response.locationAvailable()).isTrue();
        assertThat(response.matches()).hasSize(1);
        assertThat(response.matches().get(0).recyclerId()).isEqualTo(recycler.getId());
        assertThat(response.matches().get(0).netReturn()).isGreaterThan(BigDecimal.ZERO);
        assertThat(response.matches().get(0).explanation()).isNotBlank();
    }

    @Test
    void matchingWithoutLocationExplainsWhy() {
        LotDtos.CreateLotRequest withoutLocation = new LotDtos.CreateLotRequest(
                UUID.randomUUID(), pcb.getId(), new BigDecimal("5"),
                null, null, null, "Coimbatore", null, null, null, null, null, null);

        LotDtos.LotDetail created = lotService.create(withoutLocation, collector.getId());
        MatchDtos.MatchesResponse response = matchingService.matches(created.id(), collector.getId());

        assertThat(response.locationAvailable()).isFalse();
        assertThat(response.matches()).isEmpty();
        assertThat(response.message()).contains("location");
    }

    @Test
    void syncIsIdempotentAndReportsPartialFailures() {
        UUID ok = UUID.randomUUID();
        UUID duplicate = UUID.randomUUID();
        LotDtos.SyncLotRequest good = new LotDtos.SyncLotRequest(
                ok, pcb.getId(), new BigDecimal("7.5"), null,
                new BigDecimal("11.0168"), new BigDecimal("76.9558"), null, "Coimbatore", null, null, null, null);
        LotDtos.SyncLotRequest invalid = new LotDtos.SyncLotRequest(
                duplicate, 999_999L, new BigDecimal("7.5"), null,
                null, null, null, null, null, null, null, null);

        var first = lotService.sync(new LotDtos.SyncLotsRequest(List.of(good, invalid)), collector.getId());
        assertThat(first.synced()).isEqualTo(1);
        assertThat(first.failed()).isEqualTo(1);

        var second = lotService.sync(new LotDtos.SyncLotsRequest(List.of(good)), collector.getId());
        assertThat(second.synced()).isEqualTo(1);
        assertThat(lotRepository.count()).isEqualTo(1);
    }

    @Test
    void ledgerImmutabilityTriggerExists() {
        Integer triggers = jdbcTemplate.queryForObject(
                "select count(*) from pg_trigger where tgname = 'trg_ledger_entry_immutable'",
                Integer.class);
        assertThat(triggers).isEqualTo(1);
    }
}
