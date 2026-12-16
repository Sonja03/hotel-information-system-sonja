package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.requests.AssignCancellationPolicyRequest;
import org.unibl.etf.blueStars.models.requests.CancellationPolicyRequest;
import org.unibl.etf.blueStars.models.responses.CancellationPolicyResponse;
import org.unibl.etf.blueStars.models.responses.RatePlanResponse;
import org.unibl.etf.blueStars.services.CancellationPolicyService;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/cancellation-policies")
@RequiredArgsConstructor
@Tag(name = "Cancellation policies")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class CancellationPolicyController {
    private final CancellationPolicyService policyService;

    @GetMapping
    public List<CancellationPolicyResponse> list(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return policyService.list(includeInactive);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CancellationPolicyResponse create(@Valid @RequestBody CancellationPolicyRequest request) {
        return policyService.create(request);
    }

    @PutMapping("/{policyId}")
    public CancellationPolicyResponse update(
            @PathVariable Integer policyId, @Valid @RequestBody CancellationPolicyRequest request
    ) {
        return policyService.update(policyId, request);
    }

    @PutMapping("/rate-plans/{ratePlanId}")
    public RatePlanResponse assignToRatePlan(
            @PathVariable Integer ratePlanId, @RequestBody AssignCancellationPolicyRequest request
    ) {
        return policyService.assignToRatePlan(ratePlanId, request);
    }
}
