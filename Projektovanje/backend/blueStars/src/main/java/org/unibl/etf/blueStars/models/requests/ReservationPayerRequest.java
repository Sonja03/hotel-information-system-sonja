package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.unibl.etf.blueStars.models.enums.PayerType;

public record ReservationPayerRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull PayerType payerType,
        @Size(max = 40) String taxId,
        @Email @Size(max = 160) String email,
        @Size(max = 200) String address,
        boolean primary
) {
}
