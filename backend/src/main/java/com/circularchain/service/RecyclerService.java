package com.circularchain.service;

import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class RecyclerService {

    private final RecyclerRepository recyclerRepository;
    private final MaterialRepository materialRepository;
    private final LotRepository lotRepository;
    private final HandoverRepository handoverRepository;

    public RecyclerService(RecyclerRepository recyclerRepository,
                           MaterialRepository materialRepository,
                           LotRepository lotRepository,
                           HandoverRepository handoverRepository) {
        this.recyclerRepository = recyclerRepository;
        this.materialRepository = materialRepository;
        this.lotRepository = lotRepository;
        this.handoverRepository = handoverRepository;
    }

    @Transactional(readOnly = true)
    public RecyclerDtos.RecyclerProfileResponse profile(Long recyclerId) {
        Recycler recycler = find(recyclerId);
        return new RecyclerDtos.RecyclerProfileResponse(
                recycler.getId(),
                recycler.getName(),
                recycler.getPhone(),
                recycler.getAuthorizationNo(),
                recycler.getCity(),
                recycler.isAuthorized(),
                recycler.isActive(),
                recycler.getReliability(),
                recycler.getMinQuantityKg(),
                recycler.getMaterials().stream()
                        .map(link -> link.getMaterial().getCode())
                        .sorted()
                        .toList(),
                recycler.getMaterials().stream()
                        .map(link -> new RecyclerDtos.MaterialPriceView(
                                link.getMaterial().getId(),
                                link.getMaterial().getCode(),
                                link.getMaterial().getName(),
                                link.getPricePerKg()))
                        .toList());
    }

    /** Replaces the recycler's accepted categories and buying prices. */
    @Transactional
    public RecyclerDtos.RecyclerProfileResponse updateMaterials(
            Long recyclerId, RecyclerDtos.UpdateMaterialsRequest request) {
        Recycler recycler = find(recyclerId);

        Set<Long> seen = new HashSet<>();
        List<RecyclerMaterial> links = new ArrayList<>();
        for (RecyclerDtos.MaterialPriceItem item : request.materials()) {
            if (!seen.add(item.materialId())) {
                throw ApiException.badRequest("A material was listed more than once.");
            }
            Material material = materialRepository.findById(item.materialId())
                    .filter(Material::isActive)
                    .orElseThrow(() -> ApiException.badRequest("One of the selected materials is unavailable."));
            links.add(new RecyclerMaterial(recycler, material, Money.round(item.pricePerKg())));
        }
        if (links.isEmpty()) {
            throw ApiException.badRequest("Please keep at least one accepted material.");
        }

        recycler.getMaterials().clear();
        recycler.getMaterials().addAll(links);
        if (request.minQuantityKg() != null) {
            recycler.setMinQuantityKg(Money.kg(request.minQuantityKg()));
        }
        recyclerRepository.save(recycler);
        return profile(recyclerId);
    }

    @Transactional(readOnly = true)
    public RecyclerDtos.RecyclerStatsResponse stats(Long recyclerId) {
        Recycler recycler = find(recyclerId);
        List<Lot> lots = lotRepository.findBySelectedRecyclerIdAndStatusInOrderByCreatedAtDesc(
                recyclerId,
                List.of(LotStatus.MATCHED, LotStatus.HANDED_OVER, LotStatus.COMPLETED));

        long awaiting = lots.stream().filter(l -> l.getStatus() == LotStatus.MATCHED).count();
        long inProgress = lots.stream().filter(l -> l.getStatus() == LotStatus.HANDED_OVER).count();
        long completed = lots.stream().filter(l -> l.getStatus() == LotStatus.COMPLETED).count();
        BigDecimal earned = handoverRepository.totalForRecycler(recyclerId);

        return new RecyclerDtos.RecyclerStatsResponse(
                awaiting, inProgress, completed, earned == null ? BigDecimal.ZERO : earned,
                recycler.getReliability(), recycler.getMinQuantityKg(),
                recycler.getMaterials().size());
    }

    private Recycler find(Long recyclerId) {
        return recyclerRepository.findById(recyclerId)
                .orElseThrow(() -> ApiException.notFound("Recycler profile not found"));
    }
}
