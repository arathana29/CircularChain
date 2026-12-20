package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.Account;
import com.circularchain.entity.ConsentRecord;
import com.circularchain.entity.DataRequest;
import com.circularchain.entity.Handover;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.Lot;
import com.circularchain.entity.MediaRecord;
import com.circularchain.entity.Payment;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.ConsentRecordRepository;
import com.circularchain.repository.DataRequestRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MediaRecordRepository;
import com.circularchain.repository.PaymentRepository;
import com.circularchain.security.AccountPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data export, consent and erasure.
 *
 * <p>The ledger is immutable and must stay complete, so erasure pseudonymises
 * personal fields and removes photos instead of deleting financial history. The
 * outcome is recorded and the account is deactivated. This is a documented,
 * partial erasure: see docs/PRIVACY.md.</p>
 *
 * <p>Export walks every page of the account's records. It is complete, and the
 * response says so explicitly. If the page walk hits its safety ceiling the
 * response reports {@code complete=false} with a reason instead of silently
 * cutting the data.</p>
 */
@Service
public class PrivacyService {

    private static final int PAGE_SIZE = 200;
    private static final int MAX_PAGES = 5_000;

    private final AccountRepository accountRepository;
    private final LotRepository lotRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final HandoverRepository handoverRepository;
    private final PaymentRepository paymentRepository;
    private final MediaRecordRepository mediaRecordRepository;
    private final ConsentRecordRepository consentRepository;
    private final DataRequestRepository dataRequestRepository;
    private final TokenService tokenService;
    private final MediaService mediaService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final CircularChainProperties properties;

    public PrivacyService(AccountRepository accountRepository,
                          LotRepository lotRepository,
                          LedgerEntryRepository ledgerEntryRepository,
                          HandoverRepository handoverRepository,
                          PaymentRepository paymentRepository,
                          MediaRecordRepository mediaRecordRepository,
                          ConsentRecordRepository consentRepository,
                          DataRequestRepository dataRequestRepository,
                          TokenService tokenService,
                          MediaService mediaService,
                          PasswordEncoder passwordEncoder,
                          AuditService auditService,
                          CircularChainProperties properties) {
        this.accountRepository = accountRepository;
        this.lotRepository = lotRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.handoverRepository = handoverRepository;
        this.paymentRepository = paymentRepository;
        this.mediaRecordRepository = mediaRecordRepository;
        this.consentRepository = consentRepository;
        this.dataRequestRepository = dataRequestRepository;
        this.tokenService = tokenService;
        this.mediaService = mediaService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.properties = properties;
    }

    /** Everything held about the requesting account. Never includes another user's data. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(AccountPrincipal principal) {
        Account account = account(principal);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", Instant.now().toString());
        data.put("format", "circularchain-export-v1");

        Map<String, Object> identity = new LinkedHashMap<>();
        identity.put("accountId", account.getId());
        identity.put("phone", account.getPhone());
        identity.put("role", account.getRole().name());
        identity.put("active", account.isActive());
        identity.put("anonymised", account.isAnonymised());
        identity.put("createdAt", account.getCreatedAt());
        identity.put("lastLoginAt", account.getLastLoginAt());
        if (account.getCollector() != null) {
            Map<String, Object> profile = new LinkedHashMap<>();
            profile.put("name", account.getCollector().getName());
            profile.put("phone", account.getCollector().getPhone());
            profile.put("village", account.getCollector().getVillage());
            profile.put("city", account.getCollector().getCity());
            profile.put("district", account.getCollector().getDistrict());
            profile.put("state", account.getCollector().getState());
            profile.put("latitude", account.getCollector().getLatitude());
            profile.put("longitude", account.getCollector().getLongitude());
            profile.put("preferredLanguage", account.getCollector().getPreferredLanguage());
            identity.put("collectorProfile", profile);
        }
        if (account.getRecycler() != null) {
            Map<String, Object> profile = new LinkedHashMap<>();
            profile.put("name", account.getRecycler().getName());
            profile.put("phone", account.getRecycler().getPhone());
            profile.put("authorizationNo", account.getRecycler().getAuthorizationNo());
            profile.put("contactPerson", account.getRecycler().getContactPerson());
            profile.put("address", account.getRecycler().getAddress());
            profile.put("city", account.getRecycler().getCity());
            profile.put("authorized", account.getRecycler().isAuthorized());
            identity.put("recyclerProfile", profile);
        }
        data.put("identity", identity);

        boolean complete = true;
        List<String> notes = new ArrayList<>();
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("lots", 0);
        counts.put("handovers", 0);
        counts.put("ledgerEntries", 0);
        counts.put("payments", 0);
        counts.put("photos", 0);
        counts.put("consents", 0);
        counts.put("dataRequests", 0);

        if (account.getCollector() != null) {
            Long collectorId = account.getCollector().getId();

            List<Map<String, Object>> lots = new ArrayList<>();
            for (int page = 0; page < MAX_PAGES; page++) {
                Page<Lot> slice = lotRepository.findByCollectorIdOrderByCreatedAtDesc(
                        collectorId, PageRequest.of(page, PAGE_SIZE));
                slice.forEach(lot -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("lotId", lot.getId());
                    item.put("status", lot.getStatus().name());
                    item.put("estimatedWeightKg", lot.getEstimatedWeightKg());
                    item.put("city", lot.getCity());
                    item.put("district", lot.getDistrict());
                    item.put("state", lot.getState());
                    item.put("address", lot.getAddress());
                    item.put("latitude", lot.getLatitude());
                    item.put("longitude", lot.getLongitude());
                    item.put("note", lot.getNotes());
                    item.put("createdAt", lot.getCreatedAt());
                    lots.add(item);
                });
                if (slice.isLast()) {
                    break;
                }
                if (page == MAX_PAGES - 1) {
                    complete = false;
                    notes.add("The lot history is larger than the export ceiling.");
                }
            }
            data.put("lots", lots);
            counts.put("lots", lots.size());

            List<Map<String, Object>> ledger = new ArrayList<>();
            for (int page = 0; page < MAX_PAGES; page++) {
                Page<LedgerEntry> slice = ledgerEntryRepository
                        .findByCollectorIdOrderByCreatedAtDesc(collectorId,
                                PageRequest.of(page, PAGE_SIZE));
                slice.forEach(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("entryId", entry.getId());
                    item.put("lotId", entry.getLot().getId());
                    item.put("type", entry.getEntryType().name());
                    item.put("amount", entry.getAmount());
                    item.put("description", entry.getDescription());
                    item.put("createdAt", entry.getCreatedAt());
                    ledger.add(item);
                });
                if (slice.isLast()) {
                    break;
                }
                if (page == MAX_PAGES - 1) {
                    complete = false;
                    notes.add("The ledger history is larger than the export ceiling.");
                }
            }
            data.put("ledger", ledger);
            counts.put("ledgerEntries", ledger.size());

            List<Map<String, Object>> handovers = new ArrayList<>();
            for (int page = 0; page < MAX_PAGES; page++) {
                Page<Handover> slice = handoverRepository
                        .findByLotCollectorIdOrderBySubmittedAtDesc(collectorId,
                                PageRequest.of(page, PAGE_SIZE));
                slice.forEach(handover -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("handoverId", handover.getId());
                    item.put("lotId", handover.getLot().getId());
                    item.put("status", handover.getStatus().name());
                    item.put("actualWeightKg", handover.getActualWeightKg());
                    item.put("finalPricePerKg", handover.getFinalPricePerKg());
                    item.put("totalAmount", handover.getTotalAmount());
                    item.put("paymentMode", handover.getPaymentMode() == null
                            ? null : handover.getPaymentMode().name());
                    item.put("submittedAt", handover.getSubmittedAt());
                    item.put("collectorConfirmedAt", handover.getCollectorConfirmedAt());
                    handovers.add(item);
                });
                if (slice.isLast()) {
                    break;
                }
                if (page == MAX_PAGES - 1) {
                    complete = false;
                    notes.add("The handover history is larger than the export ceiling.");
                }
            }
            data.put("handovers", handovers);
            counts.put("handovers", handovers.size());

            List<Map<String, Object>> payments = new ArrayList<>();
            for (Payment payment : paymentRepository.findAllForCollector(collectorId)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("paymentId", payment.getId());
                item.put("handoverId", payment.getHandover().getId());
                item.put("mode", payment.getMode().name());
                item.put("status", payment.getStatus().name());
                item.put("amount", payment.getAmount());
                item.put("reference", payment.getReference());
                item.put("note", payment.getNote());
                item.put("paidAt", payment.getPaidAt());
                item.put("collectorConfirmedAt", payment.getCollectorConfirmedAt());
                item.put("createdAt", payment.getCreatedAt());
                payments.add(item);
            }
            data.put("payments", payments);
            counts.put("payments", payments.size());
        }

        List<Map<String, Object>> photos = new ArrayList<>();
        for (int page = 0; page < MAX_PAGES; page++) {
            Page<MediaRecord> slice = mediaRecordRepository
                    .findByOwnerAccountIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                            account.getId(), PageRequest.of(page, PAGE_SIZE));
            slice.forEach(record -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("contentType", record.getContentType());
                item.put("byteSize", record.getByteSize());
                item.put("width", record.getWidth());
                item.put("height", record.getHeight());
                item.put("lotId", record.getLotId());
                item.put("uploadedAt", record.getCreatedAt());
                // The file itself is not embedded. The owner can open the photo
                // through the app while the account is active.
                photos.add(item);
            });
            if (slice.isLast()) {
                break;
            }
            if (page == MAX_PAGES - 1) {
                complete = false;
                notes.add("The photo list is larger than the export ceiling.");
            }
        }
        data.put("photos", photos);
        counts.put("photos", photos.size());

        List<Map<String, Object>> consents = new ArrayList<>();
        for (ConsentRecord consent : consentRepository.findByAccountIdOrderByAcceptedAtDesc(account.getId())) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", consent.getConsentType());
            item.put("version", consent.getVersion());
            item.put("accepted", consent.isAccepted());
            item.put("acceptedAt", consent.getAcceptedAt());
            consents.add(item);
        }
        data.put("consents", consents);
        counts.put("consents", consents.size());

        List<Map<String, Object>> dataRequests = new ArrayList<>();
        for (DataRequest request : dataRequestRepository.findByAccountIdOrderByCreatedAtDesc(account.getId())) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", request.getRequestType());
            item.put("status", request.getStatus());
            item.put("createdAt", request.getCreatedAt());
            item.put("completedAt", request.getCompletedAt());
            dataRequests.add(item);
        }
        data.put("dataRequests", dataRequests);
        counts.put("dataRequests", dataRequests.size());

        notes.add("Security logs are not personal data and are kept for the audit retention period.");
        notes.add("Photos of a shared handover may also appear in the other party's records.");
        data.put("counts", counts);
        data.put("complete", complete);
        data.put("notes", notes);
        return data;
    }

    @Transactional
    public Map<String, Object> acceptConsent(AccountPrincipal principal, String version, String locale) {
        Account account = account(principal);
        String consentVersion = version == null || version.isBlank()
                ? properties.getPrivacy().getConsentVersion() : version.trim();

        ConsentRecord consent = consentRepository
                .findTopByAccountIdAndConsentTypeOrderByAcceptedAtDesc(account.getId(), "PRIVACY_NOTICE")
                .filter(existing -> existing.getVersion().equals(consentVersion))
                .orElseGet(ConsentRecord::new);
        consent.setAccountId(account.getId());
        consent.setConsentType("PRIVACY_NOTICE");
        consent.setVersion(consentVersion);
        consent.setAccepted(true);
        consent.setLocale(locale);
        consentRepository.save(consent);

        auditService.record("CONSENT_ACCEPTED", "account", account.getId(), "version=" + consentVersion);
        return Map.of("version", consentVersion, "acceptedAt", consent.getAcceptedAt().toString());
    }

    /**
     * Pseudonymises the account, deletes its photos and records the request.
     *
     * <p>Deleted: phone number, name, address, village, GPS position, photos and
     * all sessions. Kept: lot weights, handover amounts, payments and ledger
     * entries, because financial history must stay complete and traceable. Those
     * rows no longer identify the person.</p>
     */
    @Transactional
    public Map<String, Object> requestErasure(AccountPrincipal principal) {
        Account account = account(principal);
        if (account.isAnonymised()) {
            throw ApiException.conflict("This account has already been anonymised.");
        }

        String anonymisedPhone = "anon" + account.getId();
        account.setAnonymisedAt(Instant.now());
        account.setActive(false);
        account.setPinHash(passwordEncoder.encode(java.util.UUID.randomUUID().toString()));
        account.setPhone(anonymisedPhone);
        account.revokeTokens();
        accountRepository.save(account);

        List<Lot> lots = new ArrayList<>();
        if (account.getCollector() != null) {
            var collector = account.getCollector();
            collector.setName("Removed collector " + collector.getId());
            collector.setPhone(anonymisedPhone);
            collector.setVillage(null);
            collector.setCity(null);
            collector.setDistrict(null);
            collector.setState(null);
            collector.setLatitude(null);
            collector.setLongitude(null);
            collector.setActive(false);
            lots = lotRepository.findByCollectorIdOrderByCreatedAtDesc(collector.getId());
        }
        if (account.getRecycler() != null) {
            var recycler = account.getRecycler();
            recycler.setName("Removed recycler " + recycler.getId());
            recycler.setPhone(anonymisedPhone);
            recycler.setContactPerson(null);
            recycler.setAddress(null);
            recycler.setCity(null);
            recycler.setDistrict(null);
            recycler.setState(null);
            recycler.setActive(false);
            recycler.setAuthorized(false);
        }

        // Photos are personal data. The file is deleted and the lot no longer
        // points at it. The lot row itself stays for the transaction history.
        int photosRemoved = mediaService.deleteForAccount(account.getId());
        for (Lot lot : lots) {
            mediaService.clearLotPhotos(lot);
            lot.setLatitude(null);
            lot.setLongitude(null);
            lot.setAddress(null);
            lot.setCity(null);
            lot.setDistrict(null);
            lot.setState(null);
            lot.setNotes(null);
            lotRepository.save(lot);
        }

        tokenService.revokeAll(account.getId());

        DataRequest request = new DataRequest();
        request.setAccountId(account.getId());
        request.setRequestType("ERASURE");
        request.setStatus("COMPLETED");
        request.setNote("Personal fields pseudonymised; photos deleted; financial ledger preserved.");
        request.setCompletedAt(Instant.now());
        dataRequestRepository.save(request);

        auditService.record("DATA_ERASURE_COMPLETED", "account", account.getId(),
                "pseudonymised; photos=" + photosRemoved + "; ledger preserved");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "COMPLETED");
        result.put("pseudonymised", true);
        result.put("photosDeleted", photosRemoved);
        result.put("ledgerPreserved", true);
        result.put("note", "Personal details were replaced and photos were deleted. Handover amounts, "
                + "payments and ledger entries are kept because they must stay complete and traceable.");
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> requests(AccountPrincipal principal) {
        Account account = account(principal);
        return dataRequestRepository.findByAccountIdOrderByCreatedAtDesc(account.getId()).stream()
                .map(request -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("type", request.getRequestType());
                    item.put("status", request.getStatus());
                    item.put("createdAt", request.getCreatedAt());
                    item.put("completedAt", request.getCompletedAt());
                    return item;
                })
                .toList();
    }

    private Account account(AccountPrincipal principal) {
        if (principal == null) {
            throw ApiException.unauthorized("Please log in to continue.");
        }
        return accountRepository.findById(principal.accountId())
                .orElseThrow(() -> ApiException.unauthorized("Your session is no longer valid."));
    }
}
