package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.StayPackage;

import java.util.List;

public interface StayPackageRepository extends JpaRepository<StayPackage, Integer> {
    List<StayPackage> findByActiveTrueOrderByNameAsc();
}
