package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.security.JwtService;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Creates and verifies short-lived signed URLs for stored images.
 *
 * <p>Uploaded photos are served only through this signed URL. A URL is valid
 * for a short time and is bound to the exact storage path and to the lot that
 * owns the photo. A link issued for one lot cannot be replayed for another lot,
 * and a link cannot be edited to reach a different file.</p>
 *
 * <p>A signed URL is a bearer credential. It is issued only to a caller who is
 * already allowed to see the lot, which is why no session token is required on
 * the media endpoint: a browser {@code <img>} tag cannot send one.</p>
 */
@Service
public class MediaUrlService {

    /** Folder/YYYY/MM/<random>.<jpg|png>. No traversal, no other extension. */
    private static final Pattern SAFE_PATH = Pattern.compile(
            "[A-Za-z0-9_-]{1,40}/\\d{4}/\\d{2}/[A-Za-z0-9]{1,60}\\.(jpg|png)");

    private final byte[] key;
    private final long ttlSeconds;

    public MediaUrlService(CircularChainProperties properties, JwtService jwtService) {
        this.key = deriveKey(jwtService.signingKeyBytes());
        long minutes = Math.min(
                Math.max(1, properties.getStorage().getSignedUrlMinutes()),
                Math.max(1, properties.getUpload().getMaxSignedUrlMinutes()));
        this.ttlSeconds = minutes * 60;
    }

    private byte[] deriveKey(byte[] jwtKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("circularchain-media-url".getBytes(StandardCharsets.UTF_8));
            digest.update(jwtKey);
            return digest.digest();
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot derive the media URL key", ex);
        }
    }

    public static boolean isSafePath(String storagePath) {
        return storagePath != null && SAFE_PATH.matcher(storagePath).matches();
    }

    /** @return a lot-bound relative URL, or null when the path or lot is invalid. */
    public String sign(String storagePath, Long lotId) {
        if (!isSafePath(storagePath) || lotId == null) {
            return null;
        }
        long expiry = Instant.now().getEpochSecond() + ttlSeconds;
        String signature = hmac(payload(storagePath, lotId, expiry));
        return "/api/media?p=" + storagePath
                + "&l=" + lotId
                + "&e=" + expiry + "&s=" + signature;
    }

    public boolean verify(String storagePath, Long lotId, long expiry, String signature) {
        if (!isSafePath(storagePath) || signature == null || lotId == null) {
            return false;
        }
        if (Instant.now().getEpochSecond() > expiry) {
            return false;
        }
        String expected = hmac(payload(storagePath, lotId, expiry));
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Signs a short-lived preview URL for a photo that is not attached to a
     * lot yet. The signature binds the storage path, the uploader's account id
     * and the expiry, so the uploader can see their own upload before creating
     * the lot without making the file public. Once the photo is attached to a
     * lot, the media endpoint refuses this preview URL.
     */
    public String signPreview(String storagePath, Long ownerAccountId) {
        if (!isSafePath(storagePath) || ownerAccountId == null) {
            return null;
        }
        long expiry = Instant.now().getEpochSecond() + ttlSeconds;
        String signature = hmac(previewPayload(storagePath, ownerAccountId, expiry));
        return "/api/media?p=" + storagePath
                + "&u=" + ownerAccountId
                + "&e=" + expiry + "&s=" + signature;
    }

    public boolean verifyPreview(String storagePath, Long ownerAccountId,
                                 long expiry, String signature) {
        if (!isSafePath(storagePath) || signature == null || ownerAccountId == null) {
            return false;
        }
        if (Instant.now().getEpochSecond() > expiry) {
            return false;
        }
        String expected = hmac(previewPayload(storagePath, ownerAccountId, expiry));
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    public long ttlSeconds() {
        return ttlSeconds;
    }

    private String payload(String storagePath, Long lotId, long expiry) {
        return storagePath + "|" + (lotId == null ? "-" : lotId) + "|" + expiry;
    }

    private String previewPayload(String storagePath, Long ownerAccountId, long expiry) {
        return "preview|" + storagePath + "|" + ownerAccountId + "|" + expiry;
    }

    private String hmac(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot sign media URL", ex);
        }
    }
}
