package com.circularchain.web;

import com.circularchain.config.CircularChainProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/**
 * Works out the real client address without trusting unverified headers.
 *
 * <p>{@code X-Forwarded-For} can contain anything a client wants to send. The
 * header is read only when the direct TCP peer is one of the configured trusted
 * proxies. The list is then walked from right to left, and the first address
 * that is not itself a trusted proxy is the client. A forged value at the left
 * of the list has no effect.</p>
 *
 * <p>When no proxy is configured, or the peer is not trusted, the socket
 * address is used. That is always correct and cannot be spoofed.</p>
 *
 * <p>For the single-VM deployment the trusted list must contain the private
 * network of the reverse proxy. See docs/DEPLOYMENT.md.</p>
 */
@Component
public class ClientIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ClientIpResolver.class);

    private final List<Subnet> trusted;
    private final boolean enabled;

    public ClientIpResolver(CircularChainProperties properties) {
        this.trusted = parse(properties.getProxy().getTrustedProxies());
        this.enabled = !trusted.isEmpty();
        if (!enabled) {
            log.info("No trusted proxy configured: X-Forwarded-For is ignored and the socket address is used.");
        } else {
            log.info("Trusting forwarding headers from {} configured proxy range(s).", trusted.size());
        }
    }

    public String resolve(HttpServletRequest request) {
        String remote = normalise(request.getRemoteAddr());
        if (!enabled || !isTrusted(remote)) {
            return remote;
        }

        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank()) {
            return remote;
        }

        String[] hops = forwarded.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String candidate = normalise(hops[i]);
            if (candidate.isEmpty()) {
                continue;
            }
            if (!isTrusted(candidate)) {
                return candidate;
            }
        }
        // Every hop was a trusted proxy: the leftmost is the best available answer.
        return normalise(hops[0]);
    }

    public boolean isTrusted(String address) {
        byte[] bytes = toBytes(address);
        if (bytes == null) {
            return false;
        }
        for (Subnet subnet : trusted) {
            if (subnet.contains(bytes)) {
                return true;
            }
        }
        return false;
    }

    /** Parses "10.0.0.0/8" or "127.0.0.1". Only configuration values are resolved here. */
    private List<Subnet> parse(List<String> entries) {
        List<Subnet> result = new ArrayList<>();
        if (entries == null) {
            return result;
        }
        for (String entry : entries) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String value = entry.trim();
            try {
                String host = value;
                int prefix = -1;
                int slash = value.indexOf('/');
                if (slash >= 0) {
                    host = value.substring(0, slash);
                    prefix = Integer.parseInt(value.substring(slash + 1));
                }
                byte[] bytes = InetAddress.getByName(host).getAddress();
                int maxPrefix = bytes.length * 8;
                if (prefix < 0 || prefix > maxPrefix) {
                    prefix = maxPrefix;
                }
                result.add(new Subnet(bytes, prefix));
            } catch (UnknownHostException | NumberFormatException ex) {
                log.warn("Ignoring invalid trusted proxy entry '{}'. Use an IP address or CIDR range.", value);
            }
        }
        return result;
    }

    private static String normalise(String address) {
        if (address == null) {
            return "";
        }
        String value = address.trim();
        if (value.startsWith("/") && value.contains(":")) {
            // Tomcat may present an IPv6 socket address; drop the zone id.
            value = value.substring(1);
        }
        int zone = value.indexOf('%');
        if (zone > 0) {
            value = value.substring(0, zone);
        }
        return value;
    }

    private static byte[] toBytes(String address) {
        if (address == null || address.isEmpty()) {
            return null;
        }
        try {
            // A literal only. This method is never called with untrusted input.
            if (!address.matches("[0-9a-fA-F:.]+")) {
                return null;
            }
            return InetAddress.getByName(address).getAddress();
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private record Subnet(byte[] network, int prefix) {

        boolean contains(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            int fullBytes = prefix / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (address[i] != network[i]) {
                    return false;
                }
            }
            int remainingBits = prefix % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = 0xFF << (8 - remainingBits);
            return (address[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
