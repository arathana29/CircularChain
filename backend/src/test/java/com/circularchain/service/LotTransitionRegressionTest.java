package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.OfferStatus;
import com.circularchain.entity.PaymentMode;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerOfferRepository;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regression tests for the Day 2 lifecycle guards and row locks.
 * These use isolated data only and assert database state, not just exceptions.
 */
class LotTransitionRegressionTest extends PostgresIntegrationTest {

    @Autowired private LotService lotService;
    @Autowired private HandoverService handoverService;
    @Autowired private CollectorRepository collectorRepository;
    @Autowired private RecyclerRepository recyclerRepository;
    @Autowired private MaterialRepository materialRepository;
    @Autowired private LotRepository lotRepository;
    @Autowired private HandoverRepository handoverRepository;
    @Autowired private LedgerEntryRepository ledgerEntryRepository;
    @Autowired private RecyclerOfferRepository offerRepository;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private Collector collector;
    private Material pcb;
    private Recycler recycler;
    private Recycler recycler2;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    collector = collectorRepository.save(collector("9876543210", "Transition Tester"));
                    pcb = materialRepository.findByCode("PCB").orElseThrow();
                    recycler = recyclerRepository.save(recycler("9876500001", "TNPCB/REG/1", pcb));
                    recycler2 = recyclerRepository.save(recycler("9876500002", "TNPCB/REG/2", pcb));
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

    private Recycler recycler(String phone, String authorizationNo, Material material) {
        Recycler r = new Recycler();
        r.setName("Test Recyclers " + phone);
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

    private LotDtos.LotDetail createLot() {
        LotDtos.CreateLotRequest request = new LotDtos.CreateLotRequest(
                UUID.randomUUID(), pcb.getId(), new BigDecimal("12.00"),
                new BigDecimal("11.016800"), new BigDecimal("76.955800"),
                "Kuniyamuthur", "Coimbatore", "Coimbatore", "Tamil Nadu",
                null, "Transition regression test lot", null, null);
        return lotService.create(request, collector.getId());
    }

    private void forceStatus(Long lotId, LotStatus status) {
        Lot lot = lotRepository.findById(lotId).orElseThrow();
        lot.setStatus(status);
        lotRepository.save(lot);
    }

    private Lot reload(Long lotId) {
        return lotRepository.findById(lotId).orElseThrow();
    }

    // ------------------------------------------------------------------
    // A. Recycler selection
    // ------------------------------------------------------------------

    @Test
    void selectingRecyclerForValidSelectableLotSucceeds() {
        LotDtos.LotDetail created = createLot();

        LotDtos.LotDetail matched = lotService.selectRecycler(
                created.id(), recycler.getId(), collector.getId());

        Lot stored = reload(created.id());
        assertThat(stored.getStatus()).isEqualTo(LotStatus.MATCHED);
        assertThat(stored.getSelectedRecycler().getId()).isEqualTo(recycler.getId());
        assertThat(matched.status()).isEqualTo("MATCHED");
        assertThat(matched.journey()).extracting(LotDtos.JourneyView::status)
                .containsExactly("SYNCED", "MATCHED");
    }

    @Test
    void selectingRecyclerWhenLotIsAlreadyMatchedOrLaterIsRejectedWithoutSideEffects() {
        List<LotStatus> blocked = List.of(
                LotStatus.MATCHED, LotStatus.HANDED_OVER, LotStatus.PENDING_CONFIRMATION,
                LotStatus.COMPLETED, LotStatus.DISPUTED);

        for (LotStatus status : blocked) {
            LotDtos.LotDetail created = createLot();
            lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
            if (status != LotStatus.MATCHED) {
                forceStatus(created.id(), status);
            }
            long eventsBefore = jdbcTemplate.queryForObject(
                    "select count(*) from lot_event where lot_id = ?", Long.class, created.id());

            assertThatThrownBy(() ->
                    lotService.selectRecycler(created.id(), recycler2.getId(), collector.getId()))
                    .as("selecting from %s", status)
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("cannot select a recycler");

            Lot stored = reload(created.id());
            assertThat(stored.getStatus()).isEqualTo(status);
            assertThat(stored.getSelectedRecycler().getId()).isEqualTo(recycler.getId());
            long eventsAfter = jdbcTemplate.queryForObject(
                    "select count(*) from lot_event where lot_id = ?", Long.class, created.id());
            assertThat(eventsAfter).isEqualTo(eventsBefore);
        }
    }

    @Test
    void concurrentSelectionsProduceOneWinnerAndNoConflictingSelection() throws Exception {
        LotDtos.LotDetail created = createLot();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        AtomicReference<Long> winner = new AtomicReference<>();

        for (Recycler candidate : List.of(recycler, recycler2)) {
            pool.submit(() -> {
                try {
                    start.await();
                    lotService.selectRecycler(created.id(), candidate.getId(), collector.getId());
                    winner.set(candidate.getId());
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

        Lot stored = reload(created.id());
        assertThat(success.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(1);
        assertThat(winner.get()).isNotNull();
        assertThat(stored.getStatus()).isEqualTo(LotStatus.MATCHED);
        assertThat(stored.getSelectedRecycler().getId()).isEqualTo(winner.get());
        Long matchedEvents = jdbcTemplate.queryForObject(
                "select count(*) from lot_event where lot_id = ? and status = 'MATCHED'",
                Long.class, created.id());
        assertThat(matchedEvents).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // B. Selection cancellation
    // ------------------------------------------------------------------

    @Test
    void cancellingValidSelectionRestoresSyncedAndClosesOpenOffers() {
        LotDtos.LotDetail created = createLot();
        lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
        handoverService.offer(created.id(), recycler.getId(),
                new RecyclerDtos.OfferRequest(new BigDecimal("205.00"), "Offer before cancellation"));

        LotDtos.LotDetail cancelled = lotService.cancelSelection(created.id(), collector.getId());

        Lot stored = reload(created.id());
        assertThat(stored.getStatus()).isEqualTo(LotStatus.SYNCED);
        assertThat(stored.getSelectedRecycler()).isNull();
        assertThat(handoverRepository.findByLotId(created.id())).isEmpty();
        assertThat(offerRepository.findByLotIdOrderByCreatedAtDesc(created.id()))
                .hasSize(1)
                .allMatch(offer -> offer.getStatus() == OfferStatus.REJECTED);
        assertThat(cancelled.status()).isEqualTo("SYNCED");
        assertThat(cancelled.journey()).extracting(LotDtos.JourneyView::status)
                .containsExactly("SYNCED", "MATCHED", "MATCHED", "SYNCED");
    }

    @Test
    void cancellingFromInvalidStateIsRejectedAndKeepsState() {
        List<LotStatus> blocked = List.of(
                LotStatus.SYNCED, LotStatus.HANDED_OVER, LotStatus.PENDING_CONFIRMATION,
                LotStatus.COMPLETED, LotStatus.DISPUTED);

        for (LotStatus status : blocked) {
            LotDtos.LotDetail created = createLot();
            Long selectedId = null;
            if (status != LotStatus.SYNCED) {
                lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
                selectedId = recycler.getId();
                if (status != LotStatus.MATCHED) {
                    forceStatus(created.id(), status);
                }
            }

            assertThatThrownBy(() -> lotService.cancelSelection(created.id(), collector.getId()))
                    .as("cancelling from %s", status)
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("waiting for the recycler");

            Lot stored = reload(created.id());
            assertThat(stored.getStatus()).isEqualTo(status);
            if (selectedId == null) {
                assertThat(stored.getSelectedRecycler()).isNull();
            } else {
                assertThat(stored.getSelectedRecycler().getId()).isEqualTo(selectedId);
            }
            assertThat(handoverRepository.findByLotId(created.id())).isEmpty();
        }
    }

    // ------------------------------------------------------------------
    // C. Handover submission
    // ------------------------------------------------------------------

    @Test
    void submissionAfterRecyclerAcceptanceSucceedsAndCreatesNoLedgerEntry() {
        LotDtos.LotDetail created = createLot();
        lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
        handoverService.accept(created.id(), recycler.getId(), recycler.getPhone());

        RecyclerDtos.HandoverResponse response = handoverService.submitHandover(
                created.id(), recycler.getId(), recycler.getPhone(),
                new RecyclerDtos.SubmitHandoverRequest(
                        new BigDecimal("11.80"), new BigDecimal("210.00"), PaymentMode.UPI, "test submission"));

        assertThat(response.collectorConfirmationRequired()).isTrue();
        assertThat(response.ledgerEntryId()).isNull();
        assertThat(response.totalAmount()).isEqualByComparingTo("2478.00");
        assertThat(reload(created.id()).getStatus()).isEqualTo(LotStatus.PENDING_CONFIRMATION);
        assertThat(handoverRepository.findAll()).hasSize(1);
        assertThat(handoverRepository.findByLotId(created.id()).orElseThrow().getStatus().name())
                .isEqualTo("PENDING_CONFIRMATION");
        assertThat(ledgerEntryRepository.findAll()).isEmpty();
    }

    @Test
    void submissionDirectlyFromMatchedIsRejectedWithoutCreatingHandoverOrLedger() {
        LotDtos.LotDetail created = createLot();
        lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
        long eventsBefore = jdbcTemplate.queryForObject(
                "select count(*) from lot_event where lot_id = ?", Long.class, created.id());

        assertThatThrownBy(() -> handoverService.submitHandover(
                created.id(), recycler.getId(), recycler.getPhone(),
                new RecyclerDtos.SubmitHandoverRequest(
                        new BigDecimal("11.80"), new BigDecimal("210.00"), PaymentMode.UPI, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("cannot be submitted in status MATCHED");

        Lot stored = reload(created.id());
        assertThat(stored.getStatus()).isEqualTo(LotStatus.MATCHED);
        assertThat(stored.getSelectedRecycler().getId()).isEqualTo(recycler.getId());
        assertThat(handoverRepository.findAll()).isEmpty();
        assertThat(ledgerEntryRepository.findAll()).isEmpty();
        long eventsAfter = jdbcTemplate.queryForObject(
                "select count(*) from lot_event where lot_id = ?", Long.class, created.id());
        assertThat(eventsAfter).isEqualTo(eventsBefore);
    }

    @Test
    void submissionFromUnrelatedOrTerminalStatesIsRejected() {
        List<LotStatus> blocked = List.of(
                LotStatus.SYNCED, LotStatus.REJECTED, LotStatus.COMPLETED,
                LotStatus.DISPUTED, LotStatus.PENDING_CONFIRMATION);

        for (LotStatus status : blocked) {
            LotDtos.LotDetail created = createLot();
            lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
            forceStatus(created.id(), status);

            String expectedMessage = status == LotStatus.COMPLETED
                    ? "already been completed"
                    : "cannot be submitted in status " + status;
            assertThatThrownBy(() -> handoverService.submitHandover(
                    created.id(), recycler.getId(), recycler.getPhone(),
                    new RecyclerDtos.SubmitHandoverRequest(
                            new BigDecimal("11.80"), new BigDecimal("210.00"), PaymentMode.UPI, null)))
                    .as("submitting from %s", status)
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining(expectedMessage);

            assertThat(reload(created.id()).getStatus()).isEqualTo(status);
            assertThat(handoverRepository.findAll()).isEmpty();
            assertThat(ledgerEntryRepository.findAll()).isEmpty();
        }
    }

    @Test
    void repeatedSubmissionCannotCreateDuplicateHandoverOrLedgerRecords() {
        LotDtos.LotDetail created = createLot();
        lotService.selectRecycler(created.id(), recycler.getId(), collector.getId());
        handoverService.accept(created.id(), recycler.getId(), recycler.getPhone());
        RecyclerDtos.SubmitHandoverRequest request = new RecyclerDtos.SubmitHandoverRequest(
                new BigDecimal("11.80"), new BigDecimal("210.00"), PaymentMode.UPI, null);

        RecyclerDtos.HandoverResponse first = handoverService.submitHandover(
                created.id(), recycler.getId(), recycler.getPhone(), request);

        assertThatThrownBy(() -> handoverService.submitHandover(
                created.id(), recycler.getId(), recycler.getPhone(), request))
                .isInstanceOf(ApiException.class);
        assertThat(handoverRepository.findAll()).hasSize(1);
        assertThat(ledgerEntryRepository.findAll()).isEmpty();

        handoverService.confirmByCollector(created.id(), collector.getId(), collector.getPhone(),
                new LotDtos.ConfirmHandoverRequest(true, null));

        assertThatThrownBy(() -> handoverService.submitHandover(
                created.id(), recycler.getId(), recycler.getPhone(), request))
                .isInstanceOf(ApiException.class);
        assertThat(handoverRepository.findAll()).hasSize(1);
        assertThat(handoverRepository.findByLotId(created.id()).orElseThrow().getId())
                .isEqualTo(first.handoverId());
        assertThat(ledgerEntryRepository.findAll()).hasSize(1);
        assertThat(reload(created.id()).getStatus()).isEqualTo(LotStatus.COMPLETED);
    }
}
