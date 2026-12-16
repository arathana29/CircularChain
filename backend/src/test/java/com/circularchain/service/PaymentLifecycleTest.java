package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.PaymentMode;
import com.circularchain.entity.PaymentStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.PaymentRepository;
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

/**
 * Payment state machine tests.
 *
 * <p>A payment record is a statement by the recycler. It becomes a confirmed
 * receipt only when the collector confirms it, and only when it is PAID. Nothing
 * here claims that a bank transfer happened.</p>
 */
class PaymentLifecycleTest extends PostgresIntegrationTest {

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
    private PaymentRepository paymentRepository;
    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    private Lot lot;
    private Long recyclerId;
    private Long collectorId;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    Collector collector = new Collector();
                    collector.setName("Payment Tester");
                    collector.setPhone("9876543420");
                    collector.setCity("Coimbatore");
                    collector = collectorRepository.save(collector);
                    collectorId = collector.getId();

                    Material pcb = materialRepository.findByCode("PCB").orElseThrow();

                    Recycler recycler = new Recycler();
                    recycler.setName("Payment Recyclers");
                    recycler.setPhone("9876500020");
                    recycler.setAuthorizationNo("TNPCB/PAY/20");
                    recycler.setCity("Coimbatore");
                    recycler.setLatitude(new BigDecimal("11.050000"));
                    recycler.setLongitude(new BigDecimal("77.000000"));
                    recycler.setAuthorized(true);
                    recycler.setReliability(new BigDecimal("0.800"));
                    recycler.setMaterials(List.of(
                            new RecyclerMaterial(recycler, pcb, new BigDecimal("210.00"))));
                    recycler = recyclerRepository.save(recycler);
                    recyclerId = recycler.getId();

                    Lot created = new Lot();
                    created.setCollector(collector);
                    created.setClientUuid(UUID.randomUUID());
                    created.setStatus(LotStatus.HANDED_OVER);
                    created.setEstimatedWeightKg(new BigDecimal("10.00"));
                    created.setLatitude(new BigDecimal("11.016800"));
                    created.setLongitude(new BigDecimal("76.955800"));
                    created.setCity("Coimbatore");
                    created.setSelectedRecycler(recycler);
                    LotItem item = new LotItem();
                    item.setMaterial(pcb);
                    item.setEstimatedWeightKg(new BigDecimal("10.00"));
                    created.addItem(item);
                    lot = lotRepository.save(created);
                });
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void submit() {
        handoverService.submitHandover(lot.getId(), recyclerId, "9876500020",
                new RecyclerDtos.SubmitHandoverRequest(
                        new BigDecimal("10.00"), new BigDecimal("210.00"), PaymentMode.UPI, null));
    }

    private void complete() {
        submit();
        handoverService.confirmByCollector(lot.getId(), collectorId, "9876543420",
                new LotDtos.ConfirmHandoverRequest(true, null));
    }

    private Long handoverId() {
        return handoverRepository.findByLotId(lot.getId()).orElseThrow().getId();
    }

    private PaymentDtos.RecordPaymentRequest payment(PaymentStatus status, String amount) {
        return new PaymentDtos.RecordPaymentRequest(PaymentMode.UPI, status, "UPI-REF-1",
                amount == null ? null : new BigDecimal(amount), null);
    }

    @Test
    void paymentCannotBeRecordedBeforeTheCollectorConfirms() {
        submit();

        assertThatThrownBy(() -> handoverService.recordPayment(
                handoverId(), recyclerId, "9876500020", payment(PaymentStatus.PAID, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("after the collector confirms");
        assertThat(paymentRepository.findAll()).isEmpty();
    }

    @Test
    void paymentCannotBeConfirmedBeforeTheHandoverIsComplete() {
        submit();

        assertThatThrownBy(() -> handoverService.confirmPaymentReceived(lot.getId(), collectorId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not complete");
    }

    @Test
    void amountMustMatchTheAgreedTotal() {
        complete();

        assertThatThrownBy(() -> handoverService.recordPayment(
                handoverId(), recyclerId, "9876500020", payment(PaymentStatus.PAID, "100.00")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("must equal the agreed handover total");
        assertThat(paymentRepository.findAll()).isEmpty();
    }

    @Test
    void onlyAPaidRecordCanBeConfirmed() {
        complete();
        handoverService.recordPayment(handoverId(), recyclerId, "9876500020",
                payment(PaymentStatus.PENDING, null));

        assertThatThrownBy(() -> handoverService.confirmPaymentReceived(lot.getId(), collectorId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not marked this payment as paid");
    }

    @Test
    void confirmedPaymentCannotBeConfirmedTwiceOrChanged() {
        complete();
        handoverService.recordPayment(handoverId(), recyclerId, "9876500020",
                payment(PaymentStatus.PAID, null));

        PaymentDtos.PaymentView confirmed =
                handoverService.confirmPaymentReceived(lot.getId(), collectorId);
        assertThat(confirmed.receiptConfirmed()).isTrue();
        assertThat(confirmed.amount()).isEqualByComparingTo("2100.00");
        assertThat(confirmed.paidAt()).isNotNull();

        assertThatThrownBy(() -> handoverService.confirmPaymentReceived(lot.getId(), collectorId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already confirmed");

        assertThatThrownBy(() -> handoverService.recordPayment(
                handoverId(), recyclerId, "9876500020", payment(PaymentStatus.PAID, null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already confirmed");
    }

    @Test
    void rejectedHandoverTakesNoPayment() {
        submit();
        handoverService.rejectByCollector(lot.getId(), collectorId, "Weighing is wrong");

        assertThatThrownBy(() -> handoverService.recordPayment(
                handoverId(), recyclerId, "9876500020", payment(PaymentStatus.PAID, null)))
                .isInstanceOf(ApiException.class);
        assertThat(paymentRepository.findAll()).isEmpty();
        assertThat(ledgerEntryRepository.findAll()).isEmpty();
    }

    @Test
    void completingTheHandoverWritesExactlyOneLedgerEntry() {
        complete();
        assertThat(ledgerEntryRepository.findAll()).hasSize(1);

        assertThatThrownBy(() -> handoverService.confirmByCollector(
                lot.getId(), collectorId, "9876543420",
                new LotDtos.ConfirmHandoverRequest(true, null)))
                .isInstanceOf(ApiException.class);
        assertThat(ledgerEntryRepository.findAll()).hasSize(1);
    }
}
