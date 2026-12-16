package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.requests.ConfirmReservationGroupRequest;
import org.unibl.etf.blueStars.models.requests.CreateReservationGroupRequest;
import org.unibl.etf.blueStars.models.requests.GroupRoomRequest;
import org.unibl.etf.blueStars.models.requests.ReleaseReservationGroupRequest;
import org.unibl.etf.blueStars.models.responses.ReservationGroupQuoteResponse;
import org.unibl.etf.blueStars.models.responses.ReservationGroupResponse;
import org.unibl.etf.blueStars.services.ReservationGroupService;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/reservation-groups")
@RequiredArgsConstructor
@Tag(name = "Reservation groups")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReservationGroupController {
    private final ReservationGroupService groupService;

    @GetMapping
    public List<ReservationGroupResponse> list(@RequestParam(defaultValue = "false") boolean includeClosed) {
        return groupService.list(includeClosed);
    }

    @GetMapping("/{groupId}")
    public ReservationGroupResponse find(@PathVariable Integer groupId) {
        return groupService.find(groupId);
    }

    @PostMapping
    public ResponseEntity<ReservationGroupResponse> create(
            @Valid @RequestBody CreateReservationGroupRequest request, Authentication authentication
    ) {
        ReservationGroupResponse response = groupService.create(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.groupId()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PostMapping("/{groupId}/rooms")
    public ReservationGroupResponse addRoom(
            @PathVariable Integer groupId, @Valid @RequestBody GroupRoomRequest request, Authentication authentication
    ) {
        return groupService.addRoom(groupId, request, authentication.getName());
    }

    @DeleteMapping("/{groupId}/rooms/{groupRoomId}")
    public ReservationGroupResponse removeRoom(
            @PathVariable Integer groupId, @PathVariable Integer groupRoomId, Authentication authentication
    ) {
        return groupService.removeRoom(groupId, groupRoomId, authentication.getName());
    }

    @GetMapping("/{groupId}/quote")
    public ReservationGroupQuoteResponse quote(
            @PathVariable Integer groupId, @RequestParam(required = false) BigDecimal depositPerRoom
    ) {
        return groupService.quote(groupId, depositPerRoom);
    }

    @PostMapping("/{groupId}/confirm")
    public ReservationGroupResponse confirm(
            @PathVariable Integer groupId, @Valid @RequestBody ConfirmReservationGroupRequest request,
            Authentication authentication
    ) {
        return groupService.confirm(groupId, request, authentication.getName());
    }

    @PostMapping("/{groupId}/release")
    public ReservationGroupResponse release(
            @PathVariable Integer groupId, @Valid @RequestBody ReleaseReservationGroupRequest request,
            Authentication authentication
    ) {
        return groupService.release(groupId, request, authentication.getName());
    }
}
