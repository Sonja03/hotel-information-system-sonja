package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.entities.Voucher;
import org.unibl.etf.blueStars.models.enums.UserRole;
import org.unibl.etf.blueStars.models.requests.ApartmentRequest;
import org.unibl.etf.blueStars.models.requests.ApartmentTypeRequest;
import org.unibl.etf.blueStars.models.requests.CatalogRequests;
import org.unibl.etf.blueStars.models.requests.CreateReservationRequest;
import org.unibl.etf.blueStars.services.ApartmentService;
import org.unibl.etf.blueStars.services.ApartmentTypeService;
import org.unibl.etf.blueStars.services.CatalogAdminService;
import org.unibl.etf.blueStars.services.ReservationService;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A manager edits a voucher while reception redeems it. Each side runs in its own committed
 * transaction, so the manager's save must not write back a copy read before the redemption.
 */
@SpringBootTest
class B24VoucherEditRaceIntegrationTest {
    @Autowired CatalogAdminService catalog;
    @Autowired ReservationService reservations;
    @Autowired ApartmentService apartments;
    @Autowired ApartmentTypeService apartmentTypes;
    @Autowired AppUserRepository users;
    @Autowired VoucherRepository vouchers;
    @Autowired RatePlanRepository ratePlans;
    @Autowired PlatformTransactionManager transactionManager;

    @MockitoBean S3Service storage;

    @Test
    void editWaitingOnReceptionKeepsRedemptionAndRejectsCodeOrAmountChange() throws Exception {
        Fixture fx = fixture();
        CountDownLatch redeemed = new CountDownLatch(1);
        CountDownLatch commitReception = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // Reception: book with the voucher and keep the transaction (and the row lock) open.
            Future<Integer> reception = pool.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                Integer id = reservations.create(fx.request(0), fx.agent).reservationId();
                redeemed.countDown();
                await(commitReception);
                return id;
            }));
            assertThat(redeemed.await(30, TimeUnit.SECONDS)).isTrue();

            // Manager: the screen still shows the voucher as unused and the amount is raised.
            Future<?> managerEdit = pool.submit(() -> catalog.saveVoucher(fx.voucherId,
                    new CatalogRequests.Voucher(fx.code, new BigDecimal("80.00"), true)));
            Thread.sleep(700);
            assertThat(managerEdit.isDone()).as("the edit waits for reception's row lock").isFalse();

            commitReception.countDown();
            Integer reservationId = reception.get(30, TimeUnit.SECONDS);
            assertThatThrownBy(() -> managerEdit.get(30, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(DomainConflictException.class)
                    .hasMessageContaining("used voucher");

            Voucher stored = vouchers.findById(fx.voucherId).orElseThrow();
            assertThat(redeemedBy(fx.voucherId)).isEqualTo(reservationId);
            assertThat(stored.getAmount()).isEqualByComparingTo("50.00");
            assertThat(stored.getCode()).isEqualTo(fx.code);

            // A second booking cannot reuse the code.
            assertThatThrownBy(() -> reservations.create(fx.request(10), fx.agent))
                    .hasMessageContaining("already been redeemed");
        } finally {
            commitReception.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void staleUnchangedSaveAndDeactivationKeepTheRedemption() {
        Fixture fx = fixture();
        // The manager opened the voucher before reception redeemed it in its own transaction.
        Integer reservationId = reservations.create(fx.request(0), fx.agent).reservationId();

        var unchanged = catalog.saveVoucher(fx.voucherId, new CatalogRequests.Voucher(fx.code,
                new BigDecimal("50.00"), true));
        assertThat(unchanged.redeemedReservationId()).isEqualTo(reservationId);
        assertThatThrownBy(() -> catalog.saveVoucher(fx.voucherId, new CatalogRequests.Voucher(fx.code + "X",
                new BigDecimal("50.00"), true)))
                .isInstanceOf(DomainConflictException.class);

        var deactivated = catalog.saveVoucher(fx.voucherId, new CatalogRequests.Voucher(fx.code,
                new BigDecimal("50.00"), false));
        assertThat(deactivated.active()).isFalse();
        assertThat(redeemedBy(fx.voucherId)).isEqualTo(reservationId);
        assertThatThrownBy(() -> reservations.create(fx.request(10), fx.agent))
                .hasMessageContaining("already been redeemed or is inactive");
    }

    private Integer redeemedBy(Integer voucherId) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            var reservation = vouchers.findById(voucherId).orElseThrow().getRedeemedReservation();
            return reservation == null ? null : reservation.getReservationId();
        });
    }

    private Fixture fixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        AppUser agent = users.saveAndFlush(agent(suffix));
        var type = apartmentTypes.create(new ApartmentTypeRequest("Voucher race type " + suffix, null, 2,
                new BigDecimal("100.00")));
        var room = apartments.create(new ApartmentRequest("Voucher race room " + suffix, "Address", 1,
                type.apartmentTypeId()), agent.getEmail());
        int roomOnly = ratePlans.findByActiveTrueOrderByNameAsc().stream()
                .filter(plan -> plan.getBoardType().name().equals("ROOM_ONLY"))
                .findFirst().orElseThrow().getRatePlanId();
        String code = "RACE" + suffix;
        var voucher = catalog.saveVoucher(null, new CatalogRequests.Voucher(code, new BigDecimal("50.00"), true));
        return new Fixture(agent.getEmail(), room.apartmentId(), roomOnly, code, voucher.voucherId());
    }

    private record Fixture(String agent, Integer apartmentId, int ratePlanId, String code, Integer voucherId) {
        CreateReservationRequest request(int offsetDays) {
            LocalDate arrival = LocalDate.now().plusDays(20 + offsetDays);
            return new CreateReservationRequest(apartmentId, arrival, arrival.plusDays(2), 2, 0, null, ratePlanId,
                    null, null, code, List.of(), null, null);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the test to release reception.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private static AppUser agent(String suffix) {
        AppUser user = new AppUser();
        user.setName("Voucher");
        user.setSurname("Race");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("hash");
        user.setEmail("voucher-race-" + suffix.toLowerCase() + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Address");
        user.setActive(true);
        return user;
    }
}
