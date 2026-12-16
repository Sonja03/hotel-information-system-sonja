package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.CancellationPolicy;
import org.unibl.etf.blueStars.models.entities.RatePlan;
import org.unibl.etf.blueStars.models.requests.AssignCancellationPolicyRequest;
import org.unibl.etf.blueStars.models.requests.CancellationPolicyRequest;
import org.unibl.etf.blueStars.models.responses.CancellationPolicyResponse;
import org.unibl.etf.blueStars.models.responses.RatePlanResponse;
import org.unibl.etf.blueStars.repositories.CancellationPolicyRepository;
import org.unibl.etf.blueStars.repositories.RatePlanRepository;

import java.util.List;

/** Manager maintenance of cancellation terms; existing reservations keep their own copy. */
@Service
@RequiredArgsConstructor
public class CancellationPolicyService {
    private final CancellationPolicyRepository policyRepository;
    private final RatePlanRepository ratePlanRepository;

    @Transactional(readOnly = true)
    public List<CancellationPolicyResponse> list(boolean includeInactive) {
        return (includeInactive ? policyRepository.findAllByOrderByNameAsc()
                : policyRepository.findByActiveTrueOrderByNameAsc())
                .stream().map(CancellationPolicyResponse::from).toList();
    }

    @Transactional
    public CancellationPolicyResponse create(CancellationPolicyRequest request) {
        if (policyRepository.existsByNameIgnoreCase(request.name().trim())) {
            throw new DomainConflictException("A cancellation policy with this name already exists.");
        }
        CancellationPolicy policy = new CancellationPolicy();
        apply(policy, request);
        return CancellationPolicyResponse.from(policyRepository.saveAndFlush(policy));
    }

    @Transactional
    public CancellationPolicyResponse update(Integer policyId, CancellationPolicyRequest request) {
        CancellationPolicy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new EntityNotFoundException("Cancellation policy not found."));
        if (policyRepository.existsByNameIgnoreCaseAndCancellationPolicyIdNot(request.name().trim(), policyId)) {
            throw new DomainConflictException("A cancellation policy with this name already exists.");
        }
        if (policy.isDefaultPolicy() && !request.defaultPolicy()) {
            throw new DomainConflictException("Choose another default policy before changing this one.");
        }
        apply(policy, request);
        return CancellationPolicyResponse.from(policyRepository.saveAndFlush(policy));
    }

    @Transactional
    public RatePlanResponse assignToRatePlan(Integer ratePlanId, AssignCancellationPolicyRequest request) {
        RatePlan ratePlan = ratePlanRepository.findById(ratePlanId)
                .orElseThrow(() -> new EntityNotFoundException("Rate plan not found."));
        CancellationPolicy policy = null;
        if (request.cancellationPolicyId() != null) {
            policy = policyRepository.findById(request.cancellationPolicyId())
                    .orElseThrow(() -> new EntityNotFoundException("Cancellation policy not found."));
            if (!policy.isActive()) {
                throw new DomainConflictException("An inactive cancellation policy cannot be assigned.");
            }
        }
        ratePlan.setCancellationPolicy(policy);
        ratePlanRepository.saveAndFlush(ratePlan);
        return RatePlanResponse.from(ratePlan);
    }

    private void apply(CancellationPolicy policy, CancellationPolicyRequest request) {
        if (request.defaultPolicy() && !request.active()) {
            throw new IllegalArgumentException("The default cancellation policy must be active.");
        }
        if (request.defaultPolicy()) {
            policyRepository.findFirstByDefaultPolicyTrueAndActiveTrue()
                    .filter(current -> !current.getCancellationPolicyId().equals(policy.getCancellationPolicyId()))
                    .ifPresent(current -> {
                        current.setDefaultPolicy(false);
                        policyRepository.saveAndFlush(current);
                    });
        }
        policy.setName(request.name().trim());
        policy.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().trim());
        policy.setFreeCancellationDays(request.freeCancellationDays());
        policy.setLateCancellationPercent(request.lateCancellationPercent());
        policy.setNoShowPercent(request.noShowPercent());
        policy.setNonRefundable(request.nonRefundable());
        policy.setDefaultPolicy(request.defaultPolicy());
        policy.setActive(request.active());
    }
}
