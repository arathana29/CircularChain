package com.circularchain.dto;

import com.circularchain.entity.Role;
import com.circularchain.validation.ValidPhone;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Authentication payloads.
 *
 * <p>Six-digit numeric PINs are required for every new PIN (registration and
 * change). Login accepts four to six digits so an existing account created
 * under the old four-digit rule can still sign in once and is then required to
 * set a six-digit PIN. No user is silently locked out.</p>
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterCollectorRequest(
            @NotBlank(message = "Please enter your name")
            @Size(max = 120) String name,

            @ValidPhone String phone,

            @Size(max = 120) String village,
            @Size(max = 120) String city,
            @Size(max = 120) String district,
            @Size(max = 120) String state,

            @DecimalMin(value = "-90") @DecimalMax(value = "90") BigDecimal latitude,
            @DecimalMin(value = "-180") @DecimalMax(value = "180") BigDecimal longitude,

            @Pattern(regexp = "en|ta", message = "Language must be en or ta") String preferredLanguage,

            @NotNull(message = "You must accept the privacy notice")
            Boolean consentAccepted,

            @NotBlank(message = "Please choose a PIN")
            @Pattern(regexp = "\\d{6}", message = "PIN must be exactly 6 digits") String pin
    ) {
    }

    public record RegisterRecyclerRequest(
            @NotBlank(message = "Please enter the business name")
            @Size(max = 160) String name,

            @ValidPhone String phone,

            @NotBlank(message = "Authorization number is required")
            @Size(max = 80) String authorizationNo,

            @Size(max = 120) String contactPerson,
            @Size(max = 300) String address,
            @Size(max = 120) String city,
            @Size(max = 120) String district,
            @Size(max = 120) String state,

            @NotNull(message = "Latitude is required")
            @DecimalMin(value = "-90") @DecimalMax(value = "90") BigDecimal latitude,

            @NotNull(message = "Longitude is required")
            @DecimalMin(value = "-180") @DecimalMax(value = "180") BigDecimal longitude,

            Set<Long> materialIds,

            @NotNull(message = "You must accept the privacy notice")
            Boolean consentAccepted,

            @NotBlank(message = "Please choose a PIN")
            @Pattern(regexp = "\\d{6}", message = "PIN must be exactly 6 digits") String pin
    ) {
    }

    public record LoginRequest(
            @ValidPhone String phone,
            @NotBlank(message = "PIN is required")
            @Pattern(regexp = "\\d{4,6}", message = "PIN must be 4 to 6 digits") String pin
    ) {
    }

    public record ChangePinRequest(
            @NotBlank(message = "Current PIN is required")
            @Pattern(regexp = "\\d{4,6}", message = "PIN must be 4 to 6 digits") String currentPin,

            @NotBlank(message = "New PIN is required")
            @Pattern(regexp = "\\d{6}", message = "New PIN must be exactly 6 digits") String newPin
    ) {
    }

    public record RefreshRequest(@NotBlank(message = "Refresh token is required") String refreshToken) {
    }

    public record LogoutRequest(@Size(max = 200) String refreshToken) {
    }

    public record MeResponse(
            Long accountId,
            String phone,
            Role role,
            String name,
            Long collectorId,
            Long recyclerId,
            boolean authorized,
            String preferredLanguage,
            boolean mustChangePin
    ) {
    }

    public record AuthResponse(
            String token,
            long expiresInSeconds,
            String refreshToken,
            MeResponse user
    ) {
    }
}
