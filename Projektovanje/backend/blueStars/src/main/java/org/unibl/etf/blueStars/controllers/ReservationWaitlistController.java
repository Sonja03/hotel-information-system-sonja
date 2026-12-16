package org.unibl.etf.blueStars.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.unibl.etf.blueStars.models.requests.JoinReservationWaitlistRequest;
import org.unibl.etf.blueStars.models.responses.ReservationWaitlistResponse;
import org.unibl.etf.blueStars.services.ReservationWaitlistService;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reservation-waitlist")
public class ReservationWaitlistController {
    private final ReservationWaitlistService service;

    @GetMapping
    public List<ReservationWaitlistResponse> list(@RequestParam(defaultValue = "false") boolean includeClosed) {
        return service.list(includeClosed);
    }

    @GetMapping("/{id}")
    public ReservationWaitlistResponse find(@PathVariable Integer id) {
        return service.find(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationWaitlistResponse join(
            @Valid @RequestBody JoinReservationWaitlistRequest request, Authentication authentication
    ) {
        return service.join(request, authentication.getName());
    }

    @PostMapping("/{id}/close")
    public ReservationWaitlistResponse close(@PathVariable Integer id) {
        return service.close(id);
    }
}
