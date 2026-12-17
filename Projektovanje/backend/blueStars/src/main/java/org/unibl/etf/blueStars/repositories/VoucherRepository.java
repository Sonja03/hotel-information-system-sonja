package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.unibl.etf.blueStars.models.entities.Voucher;

import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface VoucherRepository extends JpaRepository<Voucher, Integer> {
    Optional<Voucher> findByCodeIgnoreCase(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select voucher from Voucher voucher where upper(voucher.code) = upper(:code)")
    Optional<Voucher> findByCodeForUpdate(@Param("code") String code);

    /**
     * Locks the same voucher row that reception locks by code while booking, so a manager
     * edit and a redemption are serialised and the edit always sees the current redemption.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select voucher from Voucher voucher where voucher.voucherId = :id")
    Optional<Voucher> findByIdForUpdate(@Param("id") Integer id);

    /** Duplicate check that loads no entities, so it cannot leave a stale copy in the persistence context. */
    @Query("select count(voucher) > 0 from Voucher voucher where upper(voucher.code) = upper(:code) "
            + "and (:id is null or voucher.voucherId <> :id)")
    boolean existsOtherWithCode(@Param("code") String code, @Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Voucher> findByRedeemedReservationReservationId(Integer reservationId);
}
