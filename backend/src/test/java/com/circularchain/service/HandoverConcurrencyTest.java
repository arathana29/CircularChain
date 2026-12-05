package com.circularchain.service;

import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Handover;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.PaymentMode;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the SELECT ... FOR UPDATE handover guard: ten phones confirming the
 * same lot at the same moment produce exactly one handover, one ledger entry
 * and one COMPLETED status.
 */
class HandoverConcurrencyTest extends PostgresIntegrationTest {

    @Autowired
    private HandoverService handoverService;
    @Autowired
    private CollectorRepository collectorRepository;
    @Autowired
    private RecyclerRepository recyclerRepository;
    @Autowired
    private MaterialRepository materialRepository;
    @Autowired
    private LotRepository lotRepository;
    @Autowired
    private HandoverRepository handoverRepository;
    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    private Lot lot;
    private Long recyclerId;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    Collector collector = new Collector();
                    collector.setName("Concurrency Tester");
                    collector.setPhone("9876543299");
                    collector.setCity("Coimbatore");
                    collector = collectorRepository.save(collector);

                    Material pcb = materialRepository.findByCode("PCB").orElseThrow();

                    Recycler recycler = new Recycler();
                    recycler.setName("Load Test Recyclers");
                    recycler.setPhone("9876500099");
                    recycler.setAuthorizationNo("TNPCB/LOAD/99");
                    recycler.setCity("Coimbatore");
                    recycler.setLatitude(new BigDecimal("11.050000"));
                    recycler.setLongitude(new BigDecimal("77.000000"));
                    recycler.setAuthorized(true);
                    recycler.setReliability(new BigDecimal("0.800"));
                    recycler.setMaterials(List.of(
                            new RecyclerMaterial(recycler, pcb, new BigDecimal("210.00"))));
                    recycler = recyclerRepository.save(recycler);
                    recyclerId = recycler.getId();

                    lot = new Lot();
                    lot.setCollector(collector);
                    lot.setClientUuid(UUID.randomUUID());
                    lot.setStatus(LotStatus.HANDED_OVER);
                    lot.setEstimatedWeightKg(new BigDecimal("12.00"));
                    lot.setLatitude(new BigDecimal("11.016800"));
                    lot.setLongitude(new BigDecimal("76.955800"));
                    lot.setCity("Coimbatore");
                    lot.setSelectedRecycler(recycler);
                    LotItem item = new LotItem();
                    item.setMaterial(pcb);
                    item.setEstimatedWeightKg(new BigDecimal("12.00"));
                    lot.addItem(item);
                    lot = lotRepository.save(lot);
                });
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    void tenSimultaneousConfirmationsCreateOneHandoverAndOneLedgerEntry() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    handoverService.confirmHandover(
                            lot.getId(),
                            recyclerId,
                            "9876500099",
                            new RecyclerDtos.ConfirmHandoverRequest(
                                    new BigDecimal("12.20"),
                                    new BigDecimal("210.00"),
                                    PaymentMode.UPI,
                                    "concurrency test"));
                    success.incrementAndGet();
                } catch (ApiException expected) {
                    rejected.incrementAndGet();
                } catch (Exception unexpected) {
                    rejected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        List<Handover> handovers = handoverRepository.findAll();
        List<LedgerEntry> entries = ledgerEntryRepository.findAll();

        assertThat(success.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(9);
        assertThat(handovers).hasSize(1);
        assertThat(entries).hasSize(1);
        assertThat(handovers.get(0).getTotalAmount()).isEqualByComparingTo("2562.00");
        assertThat(entries.get(0).getAmount()).isEqualByComparingTo("2562.00");
        assertThat(lotRepository.findById(lot.getId()).orElseThrow().getStatus())
                .isEqualTo(LotStatus.COMPLETED);

        // The database trigger must refuse any edit of the ledger row.
        Long entryId = entries.get(0).getId();
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        jdbcTemplate.update("update ledger_entry set amount = 0 where id = ?", entryId))
                .hasMessageContaining("immutable");
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        jdbcTemplate.update("delete from ledger_entry where id = ?", entryId))
                .hasMessageContaining("immutable");
    }
}
