package org.unibl.etf.blueStars.models.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReleaseReservationGroupRequest(@NotBlank @Size(max = 300) String reason) {
}
