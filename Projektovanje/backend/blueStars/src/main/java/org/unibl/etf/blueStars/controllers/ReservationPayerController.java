package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.requests.AssignChargesRequest;
import org.unibl.etf.blueStars.models.requests.ReservationPayerRequest;
import org.unibl.etf.blueStars.models.responses.BillSplitResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPayerResponse;
import org.unibl.etf.blueStars.services.SplitBillingService;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/reservations/{reservationId}")
@RequiredArgsConstructor
@Tag(name = "Split billing")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReservationPayerController {
    private final SplitBillingService splitBillingService;

    @GetMapping("/payers")
    public List<ReservationPayerResponse> payers(@PathVariable Integer reservationId) {
        return splitBillingService.payers(reservationId);
    }

    @PostMapping("/payers")
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationPayerResponse addPayer(
            @PathVariable Integer reservationId, @Valid @RequestBody ReservationPayerRequest request
    ) {
        return splitBillingService.addPayer(reservationId, request);
    }

    @PutMapping("/payers/{payerId}")
    public ReservationPayerResponse updatePayer(
            @PathVariable Integer reservationId, @PathVariable Integer payerId,
            @Valid @RequestBody ReservationPayerRequest request
    ) {
        return splitBillingService.updatePayer(reservationId, payerId, request);
    }

    @DeleteMapping("/payers/{payerId}")
    public ResponseEntity<Void> removePayer(@PathVariable Integer reservationId, @PathVariable Integer payerId) {
        splitBillingService.removePayer(reservationId, payerId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/charge-assignments")
    public BillSplitResponse assign(
            @PathVariable Integer reservationId, @Valid @RequestBody AssignChargesRequest request
    ) {
        return splitBillingService.assign(reservationId, request);
    }

    @GetMapping("/bill-split")
    public BillSplitResponse split(@PathVariable Integer reservationId) {
        return splitBillingService.split(reservationId);
    }
}
