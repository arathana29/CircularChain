package com.circularchain.config;

import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Material;
import com.circularchain.entity.PriceKind;
import com.circularchain.entity.PriceRecord;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerMaterial;
import com.circularchain.entity.Role;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.PriceRecordRepository;
import com.circularchain.repository.RecyclerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Demo seeding.
 *
 * <p>Seeding runs only when BOTH conditions are true:</p>
 * <ol>
 *   <li>the explicit {@code demo} Spring profile is active, and</li>
 *   <li>{@code circularchain.seed.enabled} is true.</li>
 * </ol>
 *
 * <p>Outside the demo profile this runner does nothing and logs why. A
 * production deployment therefore never creates demo accounts, demo PINs or
 * simulated prices. Existing accounts are never modified: every seed is a
 * no-op when the phone number already exists.</p>
 *
 * <p>The seeded administrator is marked {@code mustChangePin}, so the first
 * successful login forces a personal six-digit PIN.</p>
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String DEMO_SOURCE = "CircularChain demo dataset (sample, not real market data)";

    private final AccountRepository accountRepository;
    private final CollectorRepository collectorRepository;
    private final RecyclerRepository recyclerRepository;
    private final MaterialRepository materialRepository;
    private final PriceRecordRepository priceRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final CircularChainProperties properties;
    private final Environment environment;

    public DataSeeder(AccountRepository accountRepository,
                      CollectorRepository collectorRepository,
                      RecyclerRepository recyclerRepository,
                      MaterialRepository materialRepository,
                      PriceRecordRepository priceRecordRepository,
                      PasswordEncoder passwordEncoder,
                      CircularChainProperties properties,
                      Environment environment) {
        this.accountRepository = accountRepository;
        this.collectorRepository = collectorRepository;
        this.recyclerRepository = recyclerRepository;
        this.materialRepository = materialRepository;
        this.priceRecordRepository = priceRecordRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean demoProfile = environment.acceptsProfiles(Profiles.of("demo"));
        if (!demoProfile) {
            log.info("Seeding skipped: the demo profile is not active. "
                    + "Demo data can only be created with --spring.profiles.active=demo.");
            return;
        }
        if (!properties.getSeed().isEnabled()) {
            log.info("Seeding skipped: circularchain.seed.enabled is false.");
            return;
        }
        if (!environment.acceptsProfiles(Profiles.of("demo"))) {
            // Defensive: a future refactor must not bypass the demo gate.
            log.error("Refusing to seed demo data outside the demo profile.");
            return;
        }

        seedAdmin();
        seedDemoData();
    }

    private void seedAdmin() {
        String phone = properties.getSeed().getAdminPhone();
        if (accountRepository.existsByPhone(phone)) {
            return;
        }
        Account admin = new Account();
        admin.setPhone(phone);
        admin.setPinHash(passwordEncoder.encode(properties.getSeed().getAdminPin()));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setMustChangePin(true);
        accountRepository.save(admin);
        log.warn("Seeded demo administrator {}. The first login must set a new six-digit PIN.", phone);
    }

    private void seedDemoData() {
        if (collectorRepository.findByPhone("9876543210").isEmpty()) {
            Collector collector = new Collector();
            collector.setName("Murugan S");
            collector.setPhone("9876543210");
            collector.setVillage("Kuniyamuthur");
            collector.setCity("Coimbatore");
            collector.setDistrict("Coimbatore");
            collector.setState("Tamil Nadu");
            collector.setLatitude(new BigDecimal("11.016800"));
            collector.setLongitude(new BigDecimal("76.955800"));
            collector.setPreferredLanguage("ta");
            collector = collectorRepository.save(collector);

            Account account = new Account();
            account.setPhone("9876543210");
            account.setPinHash(passwordEncoder.encode(properties.getSeed().getDemoPassword()));
            account.setRole(Role.COLLECTOR);
            account.setCollector(collector);
            accountRepository.save(account);
            log.info("Seeded demo collector 9876543210");
        }

        Map<String, Material> materials = materialRepository.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(Material::getCode, m -> m));

        seedRecycler("GreenLoop E-Recyclers", "9876500001", "TNPCB/2024/E/118",
                "Ravi Kumar", "SIDCO Industrial Estate, Kurichi", "Coimbatore", "Tamil Nadu",
                "11.050000", "77.000000", true, "0.910", "5",
                Map.of("PCB", "210.00", "CABLE", "320.00", "BATTERY", "48.00"), materials);

        seedRecycler("Kovai Metal Recovery", "9876500002", "TNPCB/2023/M/072",
                "Lakshmi R", "Peelamedu Ring Road", "Coimbatore", "Tamil Nadu",
                "10.990000", "76.970000", true, "0.780", "40",
                Map.of("PCB", "230.00", "CABLE", "340.00", "ALUMINIUM", "162.00"), materials);

        seedRecycler("Sundaram Battery Recyclers", "9876500003", "CPCB/B/2022/331",
                "Sundaram P", "Mettupalayam Road", "Coimbatore", "Tamil Nadu",
                "11.120000", "76.900000", true, "0.850", "20",
                Map.of("BATTERY", "52.00", "MOTOR", "102.00"), materials);

        seedRecycler("New Era Plastics", "9876500004", "TNPCB/P/2025/410",
                "Anitha M", "Ukkadam Market Road", "Coimbatore", "Tamil Nadu",
                "11.030000", "76.940000", false, "0.700", "10",
                Map.of("PLASTIC", "24.00", "ALUMINIUM", "150.00"), materials);

        seedSimulatedPrices(materials);
    }

    private void seedRecycler(String name, String phone, String authorizationNo, String contact,
                              String address, String city, String state,
                              String lat, String lng, boolean authorized, String reliability,
                              String minQty, Map<String, String> prices,
                              Map<String, Material> materials) {
        if (recyclerRepository.findByPhone(phone).isPresent()) {
            return;
        }
        Recycler recycler = new Recycler();
        recycler.setName(name);
        recycler.setPhone(phone);
        recycler.setAuthorizationNo(authorizationNo);
        recycler.setContactPerson(contact);
        recycler.setAddress(address);
        recycler.setCity(city);
        recycler.setState(state);
        recycler.setLatitude(new BigDecimal(lat));
        recycler.setLongitude(new BigDecimal(lng));
        recycler.setAuthorized(authorized);
        recycler.setActive(true);
        recycler.setReliability(new BigDecimal(reliability));
        recycler.setMinQuantityKg(new BigDecimal(minQty));
        if (authorized) {
            recycler.setVerifiedAt(java.time.Instant.now());
        }

        List<RecyclerMaterial> links = new ArrayList<>();
        prices.forEach((code, price) -> {
            Material material = materials.get(code);
            if (material != null) {
                links.add(new RecyclerMaterial(recycler, material, new BigDecimal(price)));
            }
        });
        recycler.setMaterials(links);
        recyclerRepository.save(recycler);

        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash(passwordEncoder.encode(properties.getSeed().getDemoPassword()));
        account.setRole(Role.RECYCLER);
        account.setRecycler(recycler);
        accountRepository.save(account);
        log.info("Seeded demo recycler {} ({})", name, phone);
    }

    private void seedSimulatedPrices(Map<String, Material> materials) {
        record Base(String code, String price) {
        }
        List<Base> bases = List.of(
                new Base("PCB", "210.00"),
                new Base("CABLE", "320.00"),
                new Base("BATTERY", "48.00"),
                new Base("MOTOR", "102.00"),
                new Base("ALUMINIUM", "158.00"),
                new Base("PLASTIC", "23.00"));
        String[] locations = {"Coimbatore", "Chennai", "Madurai", "Erode", "Salem"};
        double[] variations = {-0.06, -0.04, -0.02, 0.00, 0.01, 0.03, 0.05, 0.02, -0.01, 0.04};

        LocalDate today = LocalDate.now();
        for (Base base : bases) {
            Material material = materials.get(base.code());
            if (material == null) {
                continue;
            }
            boolean exists = priceRecordRepository.findAll().stream()
                    .anyMatch(record -> record.getMaterial().getId().equals(material.getId())
                            && record.getKind() == PriceKind.SIMULATED
                            && record.getSource().equals(DEMO_SOURCE));
            if (exists) {
                continue;
            }
            for (int i = 0; i < variations.length; i++) {
                PriceRecord record = new PriceRecord();
                record.setMaterial(material);
                record.setKind(PriceKind.SIMULATED);
                record.setLocation(locations[i % locations.length]);
                record.setSource(DEMO_SOURCE);
                record.setSourceDate(today.minusDays(42L - i * 4L));
                record.setPricePerKg(new BigDecimal(base.price())
                        .multiply(BigDecimal.valueOf(1 + variations[i]))
                        .setScale(2, java.math.RoundingMode.HALF_UP));
                priceRecordRepository.save(record);
            }
        }
        log.info("Demo SIMULATED price records are available. They are excluded from market estimates.");
    }
}
