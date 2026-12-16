package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.entity.Account;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.MediaRecord;
import com.circularchain.entity.Material;
import com.circularchain.entity.Role;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AccountRepository;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.MediaRecordRepository;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.support.PostgresIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves that a photo can be attached only by the account that uploaded it,
 * only once, and that a signed media link is bound to one lot and expires.
 */
@AutoConfigureMockMvc
class MediaOwnershipTest extends PostgresIntegrationTest {

    private static final String PATH = "lots/2026/12/abcdef0123456789.jpg";
    private static final String OTHER_PATH = "lots/2026/12/0011aabbccdd.jpg";

    @Autowired
    private LotService lotService;
    @Autowired
    private MediaUrlService mediaUrlService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CollectorRepository collectorRepository;
    @Autowired
    private MaterialRepository materialRepository;
    @Autowired
    private MediaRecordRepository mediaRecordRepository;
    @Autowired
    private MediaService mediaService;
    @Autowired
    private PrivacyService privacyService;
    @Autowired
    private LotRepository lotRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private MockMvc mockMvc;

    private Long ownerAccountId;
    private Long otherAccountId;
    private Long ownerCollectorId;
    private Long otherCollectorId;
    private Material pcb;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        pcb = materialRepository.findByCode("PCB").orElseThrow();

        ownerCollectorId = createCollector("9876543410", "Owner");
        otherCollectorId = createCollector("9876543411", "Other");
        ownerAccountId = createAccount("9876543410", ownerCollectorId);
        otherAccountId = createAccount("9876543411", otherCollectorId);

        saveMedia(PATH, ownerAccountId);
        saveMedia(OTHER_PATH, otherAccountId);
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private Long createCollector(String phone, String name) {
        Collector collector = new Collector();
        collector.setName(name);
        collector.setPhone(phone);
        collector.setCity("Coimbatore");
        return collectorRepository.save(collector).getId();
    }

    private Long createAccount(String phone, Long collectorId) {
        Account account = new Account();
        account.setPhone(phone);
        account.setPinHash(passwordEncoder.encode("123456"));
        account.setRole(Role.COLLECTOR);
        account.setCollector(collectorRepository.findById(collectorId).orElseThrow());
        return accountRepository.save(account).getId();
    }

    private MediaRecord saveMedia(String path, Long ownerAccountId) {
        MediaRecord record = new MediaRecord();
        record.setStoragePath(path);
        record.setOwnerAccountId(ownerAccountId);
        record.setFolder("lots");
        record.setContentType("image/jpeg");
        record.setByteSize(2048);
        record.setContentHash("0".repeat(63) + "1");
        return mediaRecordRepository.save(record);
    }

    private LotDtos.CreateLotRequest request(String photoPath) {
        return new LotDtos.CreateLotRequest(UUID.randomUUID(), pcb.getId(), new BigDecimal("5"),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"), null, "Coimbatore",
                null, null, photoPath, null, null, null);
    }

    @Test
    void ownerCanAttachOwnPhotoAndTheRecordIsBoundToTheLot() {
        LotDtos.LotDetail created = lotService.create(
                request(PATH), ownerCollectorId, ownerAccountId);

        assertThat(created.id()).isNotNull();
        MediaRecord record = mediaRecordRepository.findByStoragePath(PATH).orElseThrow();
        assertThat(record.getLotId()).isEqualTo(created.id());
        assertThat(record.getAttachedAt()).isNotNull();
    }

    @Test
    void userCannotAttachAnotherUsersPhoto() {
        assertThatThrownBy(() -> lotService.create(request(PATH), otherCollectorId, otherAccountId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("belongs to another account");
    }

    @Test
    void unknownPathIsRejected() {
        assertThatThrownBy(() -> lotService.create(
                request("lots/2026/12/deadbeefdeadbeef.jpg"), ownerCollectorId, ownerAccountId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not on the server");
    }

    @Test
    void pathTraversalIsRejected() {
        assertThatThrownBy(() -> lotService.create(
                request("../../etc/passwd"), ownerCollectorId, ownerAccountId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not valid");
        assertThat(MediaUrlService.isSafePath("../../etc/passwd")).isFalse();
    }

    @Test
    void deletedPhotoCannotBeAttached() {
        MediaRecord record = mediaRecordRepository.findByStoragePath(PATH).orElseThrow();
        record.setDeletedAt(Instant.now());
        mediaRecordRepository.save(record);

        assertThatThrownBy(() -> lotService.create(request(PATH), ownerCollectorId, ownerAccountId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("removed");
    }

    @Test
    void samePhotoCannotBeAttachedToASecondLot() {
        lotService.create(request(PATH), ownerCollectorId, ownerAccountId);

        assertThatThrownBy(() -> lotService.create(request(PATH), ownerCollectorId, ownerAccountId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already attached");
    }

    @Test
    void erasureDeletesTheStoredFileAndTombstonesThePhoto() throws Exception {
        LotDtos.LotDetail created = lotService.create(
                request(PATH), ownerCollectorId, ownerAccountId);
        Path file = mediaService.storageRoot().resolve(PATH);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "not-a-real-jpeg");

        privacyService.requestErasure(new AccountPrincipal(ownerAccountId, "9876543410",
                Role.COLLECTOR, ownerCollectorId, null));

        assertThat(Files.exists(file)).isFalse();
        MediaRecord record = mediaRecordRepository.findByStoragePath(PATH).orElseThrow();
        assertThat(record.isDeleted()).isTrue();
        assertThat(record.getLotId()).isNull();
        Lot lot = lotRepository.findById(created.id()).orElseThrow();
        assertThat(lot.getPhotoPath()).isNull();
    }

    @Test
    void previewUrlWorksForItsUploaderBeforeLotAndRejectsAnotherAccount() throws Exception {
        Path file = mediaService.storageRoot().resolve(PATH);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "not-a-real-jpeg");
        try {
            String preview = mediaUrlService.signPreview(PATH, ownerAccountId);
            assertThat(preview).contains("&u=" + ownerAccountId);

            mockMvc.perform(mediaRequest(preview)).andExpect(status().isOk());

            String wrongOwner = mediaUrlService.signPreview(PATH, otherAccountId);
            mockMvc.perform(mediaRequest(wrongOwner)).andExpect(status().isForbidden());

            // A preview signature is never accepted as a lot-bound signature.
            assertThat(mediaUrlService.verify(PATH, 99L,
                    Long.parseLong(param(preview, "e")), param(preview, "s"))).isFalse();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void previewUrlStopsWorkingAfterAttachmentAndLotUrlStillWorks() throws Exception {
        Path file = mediaService.storageRoot().resolve(PATH);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "not-a-real-jpeg");
        try {
            String preview = mediaUrlService.signPreview(PATH, ownerAccountId);
            LotDtos.LotDetail created = lotService.create(
                    request(PATH), ownerCollectorId, ownerAccountId);

            mockMvc.perform(mediaRequest(preview)).andExpect(status().isForbidden());

            String lotUrl = mediaUrlService.sign(PATH, created.id());
            mockMvc.perform(mediaRequest(lotUrl)).andExpect(status().isOk());
            assertThat(mediaUrlService.sign(PATH, null)).isNull();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private MockHttpServletRequestBuilder mediaRequest(String url) {
        MockHttpServletRequestBuilder request = get("/api/media")
                .param("p", param(url, "p"))
                .param("e", param(url, "e"))
                .param("s", param(url, "s"));
        if (url.contains("&l=")) {
            request.param("l", param(url, "l"));
        }
        if (url.contains("&u=")) {
            request.param("u", param(url, "u"));
        }
        return request;
    }

    @Test
    void signedUrlIsBoundToOneLotAndExpires() {
        LotDtos.LotDetail created = lotService.create(
                request(PATH), ownerCollectorId, ownerAccountId);

        String url = mediaUrlService.sign(PATH, created.id());
        assertThat(url).isNotNull().contains("/api/media");

        long expiry = Long.parseLong(param(url, "e"));
        String signature = param(url, "s");
        assertThat(mediaUrlService.verify(PATH, created.id(), expiry, signature)).isTrue();

        // The same signature is useless for a different lot.
        assertThat(mediaUrlService.verify(PATH, created.id() + 1, expiry, signature)).isFalse();
        // The same signature is useless for a different path.
        assertThat(mediaUrlService.verify(OTHER_PATH, created.id(), expiry, signature)).isFalse();
        // An edited expiry invalidates the signature.
        assertThat(mediaUrlService.verify(PATH, created.id(), expiry - 100_000, signature)).isFalse();
        // A past expiry is refused.
        assertThat(mediaUrlService.verify(PATH, created.id(), Instant.now().getEpochSecond() - 1,
                signature)).isFalse();
    }

    private String param(String url, String name) {
        for (String part : url.substring(url.indexOf('?') + 1).split("&")) {
            if (part.startsWith(name + "=")) {
                return part.substring(name.length() + 1);
            }
        }
        throw new IllegalArgumentException("Missing parameter " + name);
    }
}
