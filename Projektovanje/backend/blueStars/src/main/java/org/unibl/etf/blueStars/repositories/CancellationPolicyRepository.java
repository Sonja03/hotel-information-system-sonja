package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.CancellationPolicy;

import java.util.List;
import java.util.Optional;

public interface CancellationPolicyRepository extends JpaRepository<CancellationPolicy, Integer> {
    Optional<CancellationPolicy> findFirstByDefaultPolicyTrueAndActiveTrue();

    List<CancellationPolicy> findAllByOrderByNameAsc();

    List<CancellationPolicy> findByActiveTrueOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndCancellationPolicyIdNot(String name, Integer id);
}
