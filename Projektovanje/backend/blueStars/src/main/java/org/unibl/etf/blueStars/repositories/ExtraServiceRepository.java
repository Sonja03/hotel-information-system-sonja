package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.ExtraService;

import java.util.List;

public interface ExtraServiceRepository extends JpaRepository<ExtraService, Integer> {
    List<ExtraService> findByActiveTrueOrderByNameAsc();
}
