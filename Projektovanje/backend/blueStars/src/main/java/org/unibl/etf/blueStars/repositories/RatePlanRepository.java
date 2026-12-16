package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.RatePlan;

import java.util.List;

public interface RatePlanRepository extends JpaRepository<RatePlan, Integer> {
    List<RatePlan> findByActiveTrueOrderByNameAsc();
}
