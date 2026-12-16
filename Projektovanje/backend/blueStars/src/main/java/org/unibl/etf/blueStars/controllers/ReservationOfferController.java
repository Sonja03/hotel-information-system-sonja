package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.enums.ReservationOfferStatus;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.GuestEmailResponse;
import org.unibl.etf.blueStars.models.responses.PageResponse;
import org.unibl.etf.blueStars.models.responses.ReservationOfferResponse;
import org.unibl.etf.blueStars.services.ReservationOfferService;

import java.net.URI;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/reservation-offers")
@RequiredArgsConstructor
@Tag(name = "Reservation offers")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReservationOfferController {
    private final ReservationOfferService offerService;

    @GetMapping
    public PageResponse<ReservationOfferResponse> list(
            @RequestParam(required = false) @Size(max = 120) String query,
            @RequestParam(required = false) ReservationOfferStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return offerService.list(query, status, pageable);
    }

    @GetMapping("/{offerId}")
    public ReservationOfferResponse find(@PathVariable Integer offerId) {
        return offerService.find(offerId);
    }

    @PostMapping
    public ResponseEntity<ReservationOfferResponse> create(
            @Valid @RequestBody CreateReservationOfferRequest request, Authentication authentication
    ) {
        ReservationOfferResponse response = offerService.create(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.offerId()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/{offerId}/options")
    public ReservationOfferResponse addOption(
            @PathVariable Integer offerId, @Valid @RequestBody OfferOptionRequest request, Authentication authentication
    ) {
        return offerService.addOption(offerId, request, authentication.getName());
    }

    @DeleteMapping("/{offerId}/options/{optionId}")
    public ReservationOfferResponse removeOption(
            @PathVariable Integer offerId, @PathVariable Integer optionId, Authentication authentication
    ) {
        return offerService.removeOption(offerId, optionId, authentication.getName());
    }

    @PatchMapping("/{offerId}/validity")
    public ReservationOfferResponse updateValidity(
            @PathVariable Integer offerId, @Valid @RequestBody UpdateOfferValidityRequest request,
            Authentication authentication
    ) {
        return offerService.updateValidity(offerId, request, authentication.getName());
    }

    @PostMapping("/{offerId}/send")
    public ReservationOfferResponse send(@PathVariable Integer offerId, Authentication authentication) {
        return offerService.send(offerId, authentication.getName());
    }

    @GetMapping("/{offerId}/emails")
    public List<GuestEmailResponse> emails(@PathVariable Integer offerId) {
        return offerService.emails(offerId);
    }

    @PostMapping("/{offerId}/accept")
    public ReservationOfferResponse accept(
            @PathVariable Integer offerId, @Valid @RequestBody AcceptOfferRequest request, Authentication authentication
    ) {
        return offerService.accept(offerId, request, authentication.getName());
    }

    @PostMapping("/{offerId}/decline")
    public ReservationOfferResponse decline(
            @PathVariable Integer offerId, @Valid @RequestBody CloseOfferRequest request, Authentication authentication
    ) {
        return offerService.decline(offerId, request, authentication.getName());
    }
}
