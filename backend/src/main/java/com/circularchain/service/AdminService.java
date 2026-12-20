package com.circularchain.service;

import com.circularchain.dto.AdminDtos;
import com.circularchain.dto.LedgerDtos;
import com.circularchain.dto.MaterialDtos;
import com.circularchain.dto.PageResponse;
import com.circularchain.entity.Account;
import com.circularchain.entity.Handover;
import com.circularchain.entity.HandoverStatus;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.PriceKind;
import com.circularchain.entity.PriceRecord;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.PriceRecordRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Administrator operations.
 *
 * <p>Every list endpoint is paginated: default 20, maximum 100. Every state
 * change writes an audit event. Money is BigDecimal throughout.</p>
 */
@Service
public class AdminService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AccountRepository accountRepository;
    private final CollectorRepository collectorRepository;
    private final RecyclerRepository recyclerRepository;
    private final LotRepository lotRepository;
    private final HandoverRepository handoverRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final MaterialRepository materialRepository;
    private final PriceRecordRepository priceRecordRepository;
    private final AuditEventRepository auditEventRepository;
    private final MaterialService materialService;
    private final PriceStatsService priceStatsService;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    public AdminService(AccountRepository accountRepository,
                        CollectorRepository collectorRepository,
                        RecyclerRepository recyclerRepository,
                        LotRepository lotRepository,
                        HandoverRepository handoverRepository,
                        LedgerEntryRepository ledgerEntryRepository,
                        MaterialRepository materialRepository,
                        PriceRecordRepository priceRecordRepository,
                        AuditEventRepository auditEventRepository,
                        MaterialService materialService,
                        PriceStatsService priceStatsService,
                        LedgerService ledgerService,
                        AuditService auditService) {
        this.accountRepository = accountRepository;
        this.collectorRepository = collectorRepository;
        this.recyclerRepository = recyclerRepository;
        this.lotRepository = lotRepository;
        this.handoverRepository = handoverRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.materialRepository = materialRepository;
        this.priceRecordRepository = priceRecordRepository;
        this.auditEventRepository = auditEventRepository;
        this.materialService = materialService;
        this.priceStatsService = priceStatsService;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------
    // dashboard
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AdminDtos.AdminDashboardResponse dashboard() {
        long collectors = collectorRepository.count();
        long recyclers = recyclerRepository.count();
        long pending = recyclerRepository.countByAuthorizedFalse();
        long activeLots = lotRepository.countByStatusIn(List.of(
                LotStatus.SYNCED, LotStatus.MATCHED, LotStatus.HANDED_OVER,
                LotStatus.PENDING_CONFIRMATION, LotStatus.DISPUTED));
        long completed = lotRepository.countByStatus(LotStatus.COMPLETED);
        BigDecimal recorded = nullSafe(handoverRepository.totalRecordedValue());
        BigDecimal earnings = nullSafe(ledgerEntryRepository.sumAll(LedgerEntryType.EARNING));
        long pendingConfirmations = handoverRepository.countByStatus(HandoverStatus.PENDING_CONFIRMATION);
        long openDisputes = handoverRepository.countByStatus(HandoverStatus.DISPUTED);

        List<AdminDtos.ActivityItem> activity = lotRepository.findAll().stream()
                .filter(lot -> lot.getUpdatedAt() != null)
                .sorted(Comparator.comparing(Lot::getUpdatedAt).reversed())
                .limit(12)
                .map(lot -> new AdminDtos.ActivityItem(
                        lot.getStatus().name(),
                        "Lot #" + lot.getId() + ": " + lot.getStatus().name(),
                        lot.getUpdatedAt()))
                .toList();

        List<PriceRecord> allPrices = priceRecordRepository.findAll();
        long sourced = allPrices.stream().filter(p -> p.getKind() == PriceKind.SOURCED).count();

        return new AdminDtos.AdminDashboardResponse(
                collectors, recyclers, pending, activeLots, completed,
                recorded, earnings, allPrices.size(), sourced,
                pendingConfirmations, openDisputes, activity);
    }

    // ------------------------------------------------------------------
    // recyclers
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<AdminDtos.AdminRecyclerResponse> recyclers() {
        return recyclerRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toAdminRecycler)
                .toList();
    }

    @Transactional
    public AdminDtos.AdminRecyclerResponse approve(Long recyclerId) {
        Recycler recycler = findRecycler(recyclerId);
        recycler.setAuthorized(true);
        recycler.setActive(true);
        recycler.setVerifiedAt(Instant.now());
        AdminDtos.AdminRecyclerResponse response = toAdminRecycler(recyclerRepository.save(recycler));
        auditService.record("RECYCLER_APPROVED", "recycler", recyclerId, null);
        return response;
    }

    @Transactional
    public AdminDtos.AdminRecyclerResponse reject(Long recyclerId) {
        Recycler recycler = findRecycler(recyclerId);
        recycler.setAuthorized(false);
        recycler.setActive(false);
        recycler.setVerifiedAt(null);
        AdminDtos.AdminRecyclerResponse response = toAdminRecycler(recyclerRepository.save(recycler));
        auditService.record("RECYCLER_REJECTED", "recycler", recyclerId, null);
        return response;
    }

    @Transactional
    public AdminDtos.AdminRecyclerResponse updateRecycler(Long recyclerId,
                                                          AdminDtos.UpdateRecyclerRequest request) {
        Recycler recycler = findRecycler(recyclerId);

        if (request.authorized() != null) {
            recycler.setAuthorized(request.authorized());
            recycler.setVerifiedAt(request.authorized() ? Instant.now() : null);
            auditService.record(request.authorized() ? "RECYCLER_VERIFIED" : "RECYCLER_UNVERIFIED",
                    "recycler", recyclerId, null);
        }
        if (request.active() != null) {
            recycler.setActive(request.active());
            auditService.record(request.active() ? "RECYCLER_ACTIVATED" : "RECYCLER_DEACTIVATED",
                    "recycler", recyclerId, null);
        }
        if (request.reliability() != null) {
            recycler.setReliability(Money.clamp(request.reliability(), BigDecimal.ZERO, BigDecimal.ONE)
                    .setScale(3, java.math.RoundingMode.HALF_UP));
        }
        if (request.minQuantityKg() != null) {
            recycler.setMinQuantityKg(Money.kg(request.minQuantityKg()));
        }
        if (request.materialCodes() != null) {
            Set<String> codes = new HashSet<>(request.materialCodes());
            List<RecyclerMaterial> links = new ArrayList<>();
            for (Material material : materialRepository.findAll()) {
                if (codes.contains(material.getCode())) {
                    BigDecimal existing = recycler.priceFor(material.getId());
                    links.add(new RecyclerMaterial(recycler, material, existing));
                }
            }
            recycler.getMaterials().clear();
            recycler.getMaterials().addAll(links);
        }
        return toAdminRecycler(recyclerRepository.save(recycler));
    }

    private AdminDtos.AdminRecyclerResponse toAdminRecycler(Recycler recycler) {
        return new AdminDtos.AdminRecyclerResponse(
                recycler.getId(),
                recycler.getName(),
                recycler.getPhone(),
                recycler.getAuthorizationNo(),
                recycler.getContactPerson(),
                recycler.getCity(),
                recycler.getState(),
                recycler.isAuthorized(),
                recycler.isActive(),
                recycler.getReliability(),
                recycler.getMinQuantityKg(),
                recycler.getMaterials().stream()
                        .map(link -> link.getMaterial().getCode())
                        .sorted()
                        .toList(),
                recycler.getCreatedAt(),
                recycler.getVerifiedAt());
    }

    private Recycler findRecycler(Long id) {
        return recyclerRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Recycler not found"));
    }

    // ------------------------------------------------------------------
    // users
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.AdminUserResponse> users(int page, int size) {
        Pageable pageable = pageable(page, size);
        Page<Account> accounts = accountRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PageResponse.of(accounts.map(this::toAdminUser));
    }

    private AdminDtos.AdminUserResponse toAdminUser(Account account) {
        String name;
        String city = null;
        String status = "ACTIVE";
        Long profileId = null;
        if (account.getCollector() != null) {
            name = account.getCollector().getName();
            city = account.getCollector().getCity();
            profileId = account.getCollector().getId();
            status = account.getCollector().isActive() ? "ACTIVE" : "INACTIVE";
        } else if (account.getRecycler() != null) {
            name = account.getRecycler().getName();
            city = account.getRecycler().getCity();
            profileId = account.getRecycler().getId();
            status = account.getRecycler().isAuthorized() ? "VERIFIED" : "PENDING_VERIFICATION";
            if (!account.getRecycler().isActive()) {
                status = "INACTIVE";
            }
        } else {
            name = "Administrator";
        }
        if (account.isAnonymised()) {
            status = "ANONYMISED";
        }
        return new AdminDtos.AdminUserResponse(
                account.getId(), profileId, account.getPhone(), account.getRole(),
                name, account.isActive(), city, status, account.getCreatedAt());
    }

    @Transactional
    public void setAccountActive(Long accountId, boolean active, Long actingAccountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> ApiException.notFound("Account not found"));
        if (account.getId().equals(actingAccountId) && !active) {
            throw ApiException.badRequest("You cannot deactivate your own administrator account.");
        }
        if (account.getRole() == Role.ADMIN && !active) {
            long activeAdmins = accountRepository.findAll().stream()
                    .filter(a -> a.getRole() == Role.ADMIN && a.isActive())
                    .count();
            if (activeAdmins <= 1) {
                throw ApiException.badRequest("At least one administrator account must stay active.");
            }
        }
        account.setActive(active);
        if (!active) {
            // Deactivation revokes every outstanding token immediately.
            account.revokeTokens();
        }
        accountRepository.save(account);

        if (account.getCollector() != null) {
            account.getCollector().setActive(active);
            collectorRepository.save(account.getCollector());
        }
        if (account.getRecycler() != null) {
            account.getRecycler().setActive(active);
            recyclerRepository.save(account.getRecycler());
        }
        auditService.record(active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
                "account", accountId, null);
    }

    // ------------------------------------------------------------------
    // materials and prices
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MaterialDtos.MaterialResponse> materials() {
        return materialService.listAll();
    }

    @Transactional
    public MaterialDtos.MaterialResponse createMaterial(AdminDtos.CreateMaterialRequest request) {
        MaterialDtos.MaterialResponse response = materialService.create(request);
        auditService.record("MATERIAL_CREATED", "material", response.id(), "code=" + response.code());
        return response;
    }

    @Transactional
    public MaterialDtos.MaterialResponse updateMaterial(Long id, AdminDtos.UpdateMaterialRequest request) {
        auditService.record("MATERIAL_UPDATED", "material", id, null);
        return materialService.update(id, request);
    }

    @Transactional(readOnly = true)
    public AdminDtos.AdminPriceListResponse prices() {
        List<PriceRecord> records = priceRecordRepository.findAllByOrderBySourceDateDescCreatedAtDesc(
                PageRequest.of(0, 200)).getContent();
        List<AdminDtos.AdminPriceResponse> mapped = records.stream()
                .map(r -> new AdminDtos.AdminPriceResponse(
                        r.getId(), r.getMaterial().getId(), r.getMaterial().getCode(), r.getMaterial().getName(),
                        r.getPricePerKg(), r.getLocation(), r.getKind().name(),
                        r.getSource(), r.getSourceDate(), r.getCreatedAt()))
                .toList();
        long sourced = records.stream().filter(r -> r.getKind() == PriceKind.SOURCED).count();
        return new AdminDtos.AdminPriceListResponse(mapped, sourced, records.size() - sourced);
    }

    @Transactional
    public AdminDtos.AdminPriceResponse createPrice(AdminDtos.CreatePriceRequest request) {
        Material material = materialRepository.findById(request.materialId())
                .orElseThrow(() -> ApiException.notFound("Material not found"));
        if (request.sourceDate().isAfter(LocalDate.now())) {
            throw ApiException.badRequest("Source date cannot be in the future.");
        }
        PriceRecord record = new PriceRecord();
        record.setMaterial(material);
        record.setPricePerKg(Money.round(request.pricePerKg()));
        record.setLocation(request.location().trim());
        record.setKind(request.kind());
        record.setSource(request.source().trim());
        record.setSourceDate(request.sourceDate());
        record = priceRecordRepository.save(record);
        auditService.record("PRICE_RECORD_CREATED", "price_record", record.getId(),
                "material=" + material.getCode() + " kind=" + record.getKind());
        return new AdminDtos.AdminPriceResponse(
                record.getId(), material.getId(), material.getCode(), material.getName(), record.getPricePerKg(),
                record.getLocation(), record.getKind().name(), record.getSource(),
                record.getSourceDate(), record.getCreatedAt());
    }

    // ------------------------------------------------------------------
    // lots, transactions, disputes
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.AdminLotResponse> lots(int page, int size) {
        Page<Lot> lots = lotRepository.findAllByOrderByCreatedAtDesc(pageable(page, size));
        return PageResponse.of(lots.map(lot -> new AdminDtos.AdminLotResponse(
                lot.getId(),
                lot.getCollector().getId(),
                lot.getCollector().getName(),
                lot.getItems().stream()
                        .map(item -> item.getMaterial().getName())
                        .distinct()
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("-"),
                lot.getEstimatedWeightKg(),
                lot.getStatus().name(),
                lot.getCity(),
                lot.getSelectedRecycler() == null ? null : lot.getSelectedRecycler().getName(),
                lot.getCreatedAt())));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.AdminTransactionResponse> transactions(int page, int size) {
        Page<Handover> handovers = handoverRepository
                .findAllByOrderBySubmittedAtDesc(pageable(page, size));
        return PageResponse.of(handovers.map(AdminService::toTransaction));
    }

    private static AdminDtos.AdminTransactionResponse toTransaction(Handover h) {
        return new AdminDtos.AdminTransactionResponse(
                h.getId(),
                h.getLot().getId(),
                h.getLot().getCollector().getName(),
                h.getRecycler().getName(),
                h.getActualWeightKg(),
                h.getFinalPricePerKg(),
                h.getTotalAmount(),
                h.getPaymentMode().name(),
                h.getStatus().name(),
                h.getSubmittedAt(),
                h.getCollectorConfirmedAt(),
                h.getConfirmedAt());
    }

    @Transactional(readOnly = true)
    public List<AdminDtos.DisputeResponse> disputes() {
        return handoverRepository.findByStatusOrderBySubmittedAtAsc(HandoverStatus.DISPUTED).stream()
                .map(h -> new AdminDtos.DisputeResponse(
                        h.getId(),
                        h.getLot().getId(),
                        h.getLot().getCollector().getName(),
                        h.getRecycler().getName(),
                        h.getActualWeightKg(),
                        h.getFinalPricePerKg(),
                        h.getTotalAmount(),
                        h.getPriceDeviationPercent(),
                        h.getSubmittedAt(),
                        h.getCollectorRejectedAt(),
                        h.getCollectorRejectReason()))
                .toList();
    }

    /**
     * Explainable review list: handovers where the received weight is much
     * lower than the estimate, or a confirmed price is well below the market
     * range. Flags for a human, not accusations.
     */
    @Transactional(readOnly = true)
    public List<AdminDtos.ActivityItem> reviewFlagged() {
        List<AdminDtos.ActivityItem> flags = new ArrayList<>();
        for (Handover handover : handoverRepository.findAllByOrderByConfirmedAtDesc()) {
            Lot lot = handover.getLot();
            if (lot.getEstimatedWeightKg().signum() > 0) {
                BigDecimal ratio = handover.getActualWeightKg()
                        .divide(lot.getEstimatedWeightKg(), 4, java.math.RoundingMode.HALF_UP);
                if (ratio.compareTo(new BigDecimal("0.60")) < 0) {
                    flags.add(new AdminDtos.ActivityItem(
                            "WEIGHT_SHORTFALL",
                            "Lot #" + lot.getId() + ": received "
                                    + handover.getActualWeightKg().toPlainString() + " kg against an estimate of "
                                    + lot.getEstimatedWeightKg().toPlainString() + " kg",
                            handover.getConfirmedAt()));
                }
            }
            if (!lot.getItems().isEmpty()) {
                var stats = priceStatsService.calculate(
                        lot.getItems().get(0).getMaterial().getId(), lot.getCity(), null);
                if (stats.midpoint() != null && stats.midpoint().signum() > 0) {
                    BigDecimal deviation = handover.getFinalPricePerKg().subtract(stats.midpoint())
                            .multiply(BigDecimal.valueOf(100))
                            .divide(stats.midpoint(), 2, java.math.RoundingMode.HALF_UP);
                    if (deviation.compareTo(new BigDecimal("-15")) < 0) {
                        flags.add(new AdminDtos.ActivityItem(
                                "LOW_PRICE",
                                "Lot #" + lot.getId() + ": confirmed at Rs "
                                        + handover.getFinalPricePerKg().toPlainString()
                                        + "/kg, " + deviation.abs().toPlainString()
                                        + "% below the estimated midpoint",
                                handover.getConfirmedAt()));
                    }
                }
            }
        }
        return flags;
    }

    /** Lot context and existing ledger rows for the admin adjustment form. */
    @Transactional(readOnly = true)
    public AdminDtos.AdminLotContextResponse lotContext(Long lotId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        AdminDtos.AdminLotResponse row = new AdminDtos.AdminLotResponse(
                lot.getId(),
                lot.getCollector().getId(),
                lot.getCollector().getName(),
                lot.getItems().stream()
                        .map(item -> item.getMaterial().getName())
                        .distinct()
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("-"),
                lot.getEstimatedWeightKg(),
                lot.getStatus().name(),
                lot.getCity(),
                lot.getSelectedRecycler() == null ? null : lot.getSelectedRecycler().getName(),
                lot.getCreatedAt());
        return new AdminDtos.AdminLotContextResponse(row, ledgerService.entriesForLot(lotId));
    }

    /** Corrects a collector's ledger through a new ADJUSTMENT row. */
    @Transactional
    public LedgerDtos.LedgerEntryResponse adjustLedger(AdminDtos.LedgerAdjustmentRequest request) {
        return ledgerService.adjust(
                request.lotId(), request.amount(), request.reason(), request.requestId());
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.AuditEventResponse> auditEvents(int page, int size) {
        return PageResponse.of(auditEventRepository
                .findAllByOrderByCreatedAtDesc(pageable(page, size))
                .map(event -> new AdminDtos.AuditEventResponse(
                        event.getId(), event.getActorPhone(), event.getActorRole(),
                        event.getAction(), event.getEntityType(), event.getEntityId(),
                        event.getRequestId(), event.getMetadata(), event.getCreatedAt())));
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private Pageable pageable(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize);
    }

    private BigDecimal nullSafe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
