package com.circularchain.service;

import com.circularchain.ai.InferenceResult;
import com.circularchain.ai.InferenceStatus;
import com.circularchain.ai.LotImageInference;
import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.AiPrediction;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.PredictionStatus;
import com.circularchain.repository.AiPredictionRepository;
import com.circularchain.repository.LotItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiPredictionServiceTest {

    private AiPredictionRepository repository;
    private LotItemRepository lotItemRepository;
    private LotImageInference inference;
    private AuditService auditService;
    private AiPredictionService service;
    private LotItem item;

    @BeforeEach
    void setUp() {
        repository = mock(AiPredictionRepository.class);
        lotItemRepository = mock(LotItemRepository.class);
        inference = mock(LotImageInference.class);
        auditService = mock(AuditService.class);
        CircularChainProperties properties = new CircularChainProperties();
        service = new AiPredictionService(repository, lotItemRepository, inference,
                properties, auditService);

        Lot lot = new Lot();
        lot.setId(5L);
        item = new LotItem();
        item.setId(10L);
        item.setLot(lot);
        when(lotItemRepository.findById(10L)).thenReturn(Optional.of(item));
        when(lotItemRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(repository.save(any())).thenAnswer(call -> {
            AiPrediction saved = call.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(1L);
            }
            return saved;
        });
        when(inference.available()).thenReturn(true);
    }

    @Test
    void storesAValidServerPredictionWithModelVersion() {
        when(inference.predict(item, "lots/a.jpg")).thenReturn(new InferenceResult(
                "CABLE", new BigDecimal("0.91"), "inf-1", "mobilenet_v3_small", "v1",
                InferenceStatus.OK, null));
        when(repository.findByInferenceId("inf-1")).thenReturn(Optional.empty());

        Optional<AiPrediction> result = service.runServerInference(item, "lots/a.jpg");

        assertThat(result).isPresent();
        assertThat(result.get().getLabel()).isEqualTo("CABLE");
        assertThat(result.get().getSource()).isEqualTo("SERVER_MODEL");
        assertThat(result.get().getModelVersion()).isEqualTo("v1");
        assertThat(result.get().getInferenceId()).isEqualTo("inf-1");
        assertThat(result.get().getStatus()).isEqualTo(PredictionStatus.SUGGESTED);
        assertThat(item.getPredictedLabel()).isEqualTo("CABLE");
    }

    @Test
    void doesNotStoreADuplicateForARetriedRequest() {
        AiPrediction existing = new AiPrediction();
        existing.setId(9L);
        existing.setLabel("CABLE");
        existing.setStatus(PredictionStatus.SUGGESTED);
        existing.setInferenceId("inf-1");
        when(inference.predict(item, "lots/a.jpg")).thenReturn(new InferenceResult(
                "CABLE", new BigDecimal("0.91"), "inf-1", "m", "v1",
                InferenceStatus.OK, null));
        when(repository.findByInferenceId("inf-1")).thenReturn(Optional.of(existing));

        Optional<AiPrediction> result = service.runServerInference(item, "lots/a.jpg");

        assertThat(result).containsSame(existing);
        verify(repository, never()).save(any());
    }

    @Test
    void uncertainResultIsRecordedForReviewWithoutALabel() {
        when(inference.predict(item, "lots/a.jpg")).thenReturn(new InferenceResult(
                null, null, "inf-2", "m", "v1", InferenceStatus.UNCERTAIN, "low"));
        when(repository.findByInferenceId("inf-2")).thenReturn(Optional.empty());

        Optional<AiPrediction> result = service.runServerInference(item, "lots/a.jpg");

        assertThat(result).isEmpty();
        ArgumentCaptor<AiPrediction> captor = ArgumentCaptor.forClass(AiPrediction.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(PredictionStatus.NEEDS_REVIEW);
        assertThat(captor.getValue().getLabel()).isNull();
    }

    @Test
    void failureIsAuditedAndNeverThrows() {
        when(inference.predict(item, "lots/a.jpg")).thenReturn(new InferenceResult(
                null, null, "inf-3", null, null, InferenceStatus.TIMEOUT, "slow"));

        assertThat(service.runServerInference(item, "lots/a.jpg")).isEmpty();
        verify(auditService).record(AiPredictionService.ACTION_TIMEOUT, "lot_item", 10L, null);
    }

    @Test
    void humanCorrectionIsAppendOnlyHistory() {
        service.recordHumanCorrection(item, "BATTERY", "9876543210");

        ArgumentCaptor<AiPrediction> captor = ArgumentCaptor.forClass(AiPrediction.class);
        verify(repository).save(captor.capture());
        AiPrediction saved = captor.getValue();
        assertThat(saved.getSource()).isEqualTo("HUMAN_CORRECTION");
        assertThat(saved.getStatus()).isEqualTo(PredictionStatus.CORRECTED);
        assertThat(saved.getLabel()).isEqualTo("BATTERY");
    }

    @Test
    void unavailableInferenceIsAuditedWithoutPredictionOrThrow() {
        when(inference.available()).thenReturn(false);

        service.inferForItem(10L, "lots/a.jpg");

        verify(inference, never()).predict(any(), any());
        verify(repository, never()).save(any());
        verify(lotItemRepository, never()).save(any());
        verify(auditService).record(
                eq(AiPredictionService.ACTION_FAILED), eq("lot_item"), eq(10L),
                contains("lot=5;reason=inference_unavailable"));
    }

    @Test
    void historyIsReadableForAnItem() {
        when(repository.findByLotItemIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());
        assertThat(service.history(10L)).isEmpty();
    }
}
