package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.AuthDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Material;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerRepository;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuthService {

    private final AccountRepository accountRepository;
    private final CollectorRepository collectorRepository;
    private final RecyclerRepository recyclerRepository;
    private final MaterialRepository materialRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CircularChainProperties properties;

    public AuthService(AccountRepository accountRepository,
                       CollectorRepository collectorRepository,
                       RecyclerRepository recyclerRepository,
                       MaterialRepository materialRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       CircularChainProperties properties) {
        this.accountRepository = accountRepository;
        this.collectorRepository = collectorRepository;
        this.recyclerRepository = recyclerRepository;
        this.materialRepository = materialRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
    }

    @Transactional
    public AuthDtos.AuthResponse registerCollector(AuthDtos.RegisterCollectorRequest request) {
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
        account = accountRepository.save(account);

        return buildResponse(account);
    }

    @Transactional
    public AuthDtos.AuthResponse registerRecycler(AuthDtos.RegisterRecyclerRequest request) {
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
        account = accountRepository.save(account);

        return buildResponse(account);
    }

    /**
     * Phone + PIN login with temporary lockout after repeated failures.
     * The account row is updated in this transaction, so failed attempts are
     * never lost.
     */
    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        String phone = normalisePhone(request.phone());
        Account account = accountRepository.findByPhone(phone)
                .orElseThrow(() -> ApiException.unauthorized("Phone number or PIN is incorrect."));

        if (!account.isActive()) {
            throw ApiException.forbidden("This account has been deactivated. Please contact support.");
        }
        if (account.isLocked()) {
            throw ApiException.tooManyRequests(
                    "Too many incorrect attempts. Please try again after "
                            + account.getLockedUntil() + ".");
        }
        if (!passwordEncoder.matches(request.pin(), account.getPinHash())) {
            int attempts = account.getFailedAttempts() + 1;
            account.setFailedAttempts(attempts);
            if (attempts >= properties.getAuth().getMaxFailedAttempts()) {
                account.setLockedUntil(Instant.now().plus(
                        properties.getAuth().getLockoutMinutes(), ChronoUnit.MINUTES));
                account.setFailedAttempts(0);
            }
            accountRepository.save(account);
            throw ApiException.unauthorized("Phone number or PIN is incorrect.");
        }

        account.setFailedAttempts(0);
        account.setLockedUntil(null);
        accountRepository.save(account);
        return buildResponse(account);
    }

    @Transactional(readOnly = true)
    public AuthDtos.MeResponse me(AccountPrincipal principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> ApiException.unauthorized("Your session is no longer valid."));
        return toMe(account);
    }

    public AuthDtos.AuthResponse buildResponse(Account account) {
        String token = jwtService.generate(account);
        return new AuthDtos.AuthResponse(token, jwtService.ttlSeconds(), toMe(account));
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
                account.getCollector() == null ? "en" : account.getCollector().getPreferredLanguage());
    }

    public static String normalisePhone(String phone) {
        return phone == null ? "" : phone.replaceAll("[\\s-]", "");
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
