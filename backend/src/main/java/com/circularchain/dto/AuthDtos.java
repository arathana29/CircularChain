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

            @NotBlank(message = "Please choose a PIN")
            @Pattern(regexp = "\\d{4}", message = "PIN must be exactly 4 digits") String pin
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

            @NotBlank(message = "Please choose a PIN")
            @Pattern(regexp = "\\d{4}", message = "PIN must be exactly 4 digits") String pin
    ) {
    }

    public record LoginRequest(
            @ValidPhone String phone,
            @NotBlank(message = "PIN is required")
            @Pattern(regexp = "\\d{4}", message = "PIN must be exactly 4 digits") String pin
    ) {
    }

    public record MeResponse(
            Long accountId,
            String phone,
            Role role,
            String name,
            Long collectorId,
            Long recyclerId,
            boolean authorized,
            String preferredLanguage
    ) {
    }

    public record AuthResponse(
            String token,
            long expiresInSeconds,
            MeResponse user
    ) {
    }
}
