package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.AuthDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.ConsentRecord;
import com.circularchain.entity.Material;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.ConsentRecordRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuthService {

    private final AccountRepository accountRepository;
    private final CollectorRepository collectorRepository;
    private final RecyclerRepository recyclerRepository;
    private final MaterialRepository materialRepository;
    private final ConsentRecordRepository consentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenService tokenService;
    private final RateLimitService rateLimitService;
    private final AuditService auditService;
    private final LoginAttemptService loginAttemptService;
    private final CircularChainProperties properties;

    public AuthService(AccountRepository accountRepository,
                       CollectorRepository collectorRepository,
                       RecyclerRepository recyclerRepository,
                       MaterialRepository materialRepository,
                       ConsentRecordRepository consentRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       TokenService tokenService,
                       RateLimitService rateLimitService,
                       AuditService auditService,
                       LoginAttemptService loginAttemptService,
                       CircularChainProperties properties) {
        this.accountRepository = accountRepository;
        this.collectorRepository = collectorRepository;
        this.recyclerRepository = recyclerRepository;
        this.materialRepository = materialRepository;
        this.consentRepository = consentRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenService = tokenService;
        this.rateLimitService = rateLimitService;
        this.auditService = auditService;
        this.loginAttemptService = loginAttemptService;
        this.properties = properties;
    }

    // ------------------------------------------------------------------
    // registration
    // ------------------------------------------------------------------

    @Transactional
    public AuthDtos.AuthResponse registerCollector(AuthDtos.RegisterCollectorRequest request,
                                                    String userAgent) {
        requireConsent(request.consentAccepted());
        String phone = normalisePhone(request.phone());
        if (accountRepository.existsByPhone(phone)) {
            throw ApiException.conflict("An account with this phone number already exists. Please log in.");
        }

        Collector collector = new Collector();
        collector.setName(request.name().trim());
        collector.setPhone(phone);
        collector.setVillage(trim(request.village()));
        collector.setCity(trim(request.city()));
        collector.setDistrict(trim(request.district()));
        collector.setState(trim(request.state()));
        collector.setLatitude(request.latitude());
        collector.setLongitude(request.longitude());
        collector.setPreferredLanguage(request.preferredLanguage() == null ? "en" : request.preferredLanguage());
        collector = collectorRepository.save(collector);

        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash(passwordEncoder.encode(request.pin()));
        account.setRole(Role.COLLECTOR);
        account.setCollector(collector);
        account.setPinChangedAt(Instant.now());
        account = accountRepository.save(account);

        recordConsent(account.getId(), request.preferredLanguage());
        auditService.record("ACCOUNT_REGISTERED", phone, Role.COLLECTOR.name(),
                "account", account.getId(), "role=COLLECTOR");

        return buildResponse(account, userAgent);
    }

    @Transactional
    public AuthDtos.AuthResponse registerRecycler(AuthDtos.RegisterRecyclerRequest request,
                                                  String userAgent) {
        requireConsent(request.consentAccepted());
        String phone = normalisePhone(request.phone());
        if (accountRepository.existsByPhone(phone)) {
            throw ApiException.conflict("An account with this phone number already exists. Please log in.");
        }
        if (recyclerRepository.findByPhone(phone).isPresent()) {
            throw ApiException.conflict("A recycler with this phone number already exists.");
        }

        Recycler recycler = new Recycler();
        recycler.setName(request.name().trim());
        recycler.setPhone(phone);
        recycler.setAuthorizationNo(request.authorizationNo().trim());
        recycler.setContactPerson(trim(request.contactPerson()));
        recycler.setAddress(trim(request.address()));
        recycler.setCity(trim(request.city()));
        recycler.setDistrict(trim(request.district()));
        recycler.setState(trim(request.state()));
        recycler.setLatitude(request.latitude());
        recycler.setLongitude(request.longitude());
        recycler.setAuthorized(false);
        recycler.setActive(true);

        List<RecyclerMaterial> links = new ArrayList<>();
        if (request.materialIds() != null && !request.materialIds().isEmpty()) {
            List<Material> materials = materialRepository.findAllById(request.materialIds());
            for (Material material : materials) {
                // Price is published later from the recycler dashboard,
                // so a new recycler never appears in recommendations by accident.
                links.add(new RecyclerMaterial(recycler, material, null));
            }
        }
        recycler.setMaterials(links);
        recycler = recyclerRepository.save(recycler);

        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash(passwordEncoder.encode(request.pin()));
        account.setRole(Role.RECYCLER);
        account.setRecycler(recycler);
        account.setPinChangedAt(Instant.now());
        account = accountRepository.save(account);

        recordConsent(account.getId(), "en");
        auditService.record("ACCOUNT_REGISTERED", phone, Role.RECYCLER.name(),
                "account", account.getId(), "role=RECYCLER");

        return buildResponse(account, userAgent);
    }

    // ------------------------------------------------------------------
    // login
    // ------------------------------------------------------------------

    /**
     * Phone + PIN login.
     *
     * <p>Three layers protect the PIN: a per-account sliding-window limit, the
     * stored failed-attempt counter with a temporary lockout, and one generic
     * error message that never reveals whether the phone number exists.</p>
     *
     * <p>This method is deliberately NOT transactional. The failed-attempt
     * counter is written by {@link LoginAttemptService} in its own committed
     * transaction, so the exception that rejects the login cannot roll the
     * counter back. The counter update also takes a row lock, so parallel
     * attempts are counted one at a time.</p>
     */
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request, String userAgent) {
        String phone = normalisePhone(request.phone());

        rateLimitService.check("login-account:" + phone,
                properties.getAuth().getLoginAttemptsPerAccountPerMinute(),
                properties.getAuth().getRateLimitWindowSeconds());

        Account account = accountRepository.findByPhone(phone).orElse(null);
        if (account == null) {
            auditService.record("LOGIN_FAILED", phone, null, "account", null, "reason=unknown_account");
            throw ApiException.unauthorized("Phone number or PIN is incorrect.");
        }
        if (account.isAnonymised()) {
            auditService.record("LOGIN_FAILED", phone, account.getRole().name(), "account",
                    account.getId(), "reason=anonymised");
            throw ApiException.unauthorized("Phone number or PIN is incorrect.");
        }
        if (!account.isActive()) {
            auditService.record("LOGIN_FAILED", phone, account.getRole().name(), "account",
                    account.getId(), "reason=inactive");
            throw ApiException.forbidden("This account has been deactivated. Please contact support.");
        }
        if (account.isLocked()) {
            auditService.record("ACCOUNT_LOCKED", phone, account.getRole().name(), "account",
                    account.getId(), "reason=locked_out");
            throw lockedOut(account.getLockedUntil());
        }
        if (!passwordEncoder.matches(request.pin(), account.getPinHash())) {
            LoginAttemptService.AttemptResult result =
                    loginAttemptService.registerFailure(account.getId());
            switch (result.outcome()) {
                case LOCKED_NOW -> {
                    auditService.record("ACCOUNT_LOCKOUT", phone, account.getRole().name(), "account",
                            account.getId(), "attempts=" + result.attempts());
                    throw lockedOut(result.lockedUntil());
                }
                case ALREADY_LOCKED -> {
                    auditService.record("ACCOUNT_LOCKED", phone, account.getRole().name(), "account",
                            account.getId(), "reason=locked_out");
                    throw lockedOut(result.lockedUntil());
                }
                default -> {
                    auditService.record("LOGIN_FAILED", phone, account.getRole().name(), "account",
                            account.getId(), "reason=wrong_pin");
                    throw ApiException.unauthorized("Phone number or PIN is incorrect.");
                }
            }
        }

        // A legacy four-digit PIN is accepted once, then must be replaced.
        boolean legacyFourDigitPin = request.pin().length() == 4;
        loginAttemptService.registerSuccess(account.getId(), legacyFourDigitPin);
        if (legacyFourDigitPin) {
            // Keep the response object in step with the committed database state.
            account.setMustChangePin(true);
        }
        account.setFailedAttempts(0);
        account.setLockedUntil(null);
        rateLimitService.clear("login-account:" + phone);

        auditService.record("LOGIN_SUCCESS", phone, account.getRole().name(), "account",
                account.getId(), null);

        return buildResponse(account, userAgent);
    }

    private ApiException lockedOut(Instant lockedUntil) {
        String detail = lockedUntil == null ? "in " + properties.getAuth().getLockoutMinutes() + " minutes"
                : "after " + lockedUntil + " UTC";
        return ApiException.tooManyRequests(
                "Too many incorrect attempts. Please try again " + detail + ".");
    }

    // ------------------------------------------------------------------
    // session management
    // ------------------------------------------------------------------

    @Transactional
    public AuthDtos.AuthResponse refresh(String refreshToken, String userAgent) {
        Account account = tokenService.rotate(refreshToken);
        return buildResponse(account, userAgent);
    }

    @Transactional
    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
        auditService.record("LOGOUT", null, null, "session", null, null);
    }

    @Transactional
    public void logoutAll(AccountPrincipal principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> ApiException.unauthorized("Your session is no longer valid."));
        account.revokeTokens();
        accountRepository.save(account);
        tokenService.revokeAll(account.getId());
        auditService.record("LOGOUT_ALL", "account", account.getId(), null);
    }

    /**
     * Changes the PIN. The current PIN is required, all old tokens are revoked
     * and a fresh session is returned so the caller stays logged in.
     */
    @Transactional
    public AuthDtos.AuthResponse changePin(AccountPrincipal principal,
                                           AuthDtos.ChangePinRequest request,
                                           String userAgent) {
        if (principal == null) {
            throw ApiException.unauthorized("Please log in to continue.");
        }
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> ApiException.unauthorized("Your session is no longer valid."));

        if (!passwordEncoder.matches(request.currentPin(), account.getPinHash())) {
            auditService.record("PIN_CHANGE_FAILED", "account", account.getId(), null);
            throw ApiException.unauthorized("Your current PIN is incorrect.");
        }
        if (request.currentPin().equals(request.newPin())) {
            throw ApiException.badRequest("Please choose a PIN you have not used before.");
        }

        account.setPinHash(passwordEncoder.encode(request.newPin()));
        account.setMustChangePin(false);
        account.setPinChangedAt(Instant.now());
        account.setFailedAttempts(0);
        account.setLockedUntil(null);
        account.revokeTokens();
        accountRepository.save(account);
        tokenService.revokeAll(account.getId());

        auditService.record("PIN_CHANGED", "account", account.getId(), null);
        return buildResponse(account, userAgent);
    }

    // ------------------------------------------------------------------
    // profile
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AuthDtos.MeResponse me(AccountPrincipal principal) {
        if (principal == null) {
            throw ApiException.unauthorized("Please log in to continue.");
        }
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> ApiException.unauthorized("Your session is no longer valid."));
        return toMe(account);
    }

    public AuthDtos.AuthResponse buildResponse(Account account, String userAgent) {
        String token = jwtService.generate(account);
        String refreshToken = tokenService.issue(account, userAgent);
        return new AuthDtos.AuthResponse(token, jwtService.ttlSeconds(), refreshToken, toMe(account));
    }

    public AuthDtos.MeResponse toMe(Account account) {
        String name = account.getCollector() != null
                ? account.getCollector().getName()
                : account.getRecycler() != null ? account.getRecycler().getName() : "Administrator";
        return new AuthDtos.MeResponse(
                account.getId(),
                account.getPhone(),
                account.getRole(),
                name,
                account.getCollector() == null ? null : account.getCollector().getId(),
                account.getRecycler() == null ? null : account.getRecycler().getId(),
                account.getRecycler() == null || account.getRecycler().isAuthorized(),
                account.getCollector() == null ? "en" : account.getCollector().getPreferredLanguage(),
                account.isMustChangePin());
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private void requireConsent(Boolean accepted) {
        if (!Boolean.TRUE.equals(accepted)) {
            throw ApiException.badRequest("Please accept the privacy notice to create an account.");
        }
    }

    private void recordConsent(Long accountId, String locale) {
        ConsentRecord consent = new ConsentRecord();
        consent.setAccountId(accountId);
        consent.setConsentType("PRIVACY_NOTICE");
        consent.setVersion(properties.getPrivacy().getConsentVersion());
        consent.setAccepted(true);
        consent.setLocale(locale == null ? "en" : locale);
        consentRepository.save(consent);
    }

    public static String normalisePhone(String phone) {
        return phone == null ? "" : phone.replaceAll("[\\s-]", "");
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
