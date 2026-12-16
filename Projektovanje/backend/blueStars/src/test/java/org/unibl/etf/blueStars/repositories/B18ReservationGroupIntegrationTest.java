package org.unibl.etf.blueStars.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.AppUser;
import org.unibl.etf.blueStars.models.enums.ReservationGroupStatus;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.UserRole;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.ApartmentDetailsResponse;
import org.unibl.etf.blueStars.models.responses.AvailableApartmentResponse;
import org.unibl.etf.blueStars.models.responses.ReservationGroupResponse;
import org.unibl.etf.blueStars.models.responses.errors.ApiErrorCode;
import org.unibl.etf.blueStars.services.ApartmentService;
import org.unibl.etf.blueStars.services.ApartmentTypeService;
import org.unibl.etf.blueStars.services.ReservationGroupService;
import org.unibl.etf.blueStars.services.ReservationService;
import org.unibl.etf.blueStars.services.interfaces.S3Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Group dossier, room block, all-or-nothing confirmation and block release. */
@SpringBootTest
class B18ReservationGroupIntegrationTest {
    @Autowired ReservationGroupService groupService;
    @Autowired ReservationService reservationService;
    @Autowired ApartmentService apartmentService;
    @Autowired ApartmentTypeService apartmentTypeService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @MockitoBean S3Service s3Service;

    @Test
    void blocksRoomsAndConfirmsTheWholeGroupInOneStep() {
        Fixture f = fixture(3);
        LocalDate arrival = LocalDate.now().plusDays(30);
        ReservationGroupResponse group = groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(0), 2, 0, 1, null),
                new GroupRoomRequest(f.rooms().get(1), 1, 1, 2, null))), f.email());

        assertThat(group.status()).isEqualTo(ReservationGroupStatus.BLOCKED);
        assertThat(group.roomCount()).isEqualTo(2);
        assertThat(group.rooms()).allMatch(room -> room.available() && room.reservationId() == null);

        List<Integer> searchable = reservationService.findAvailability(arrival, arrival.plusDays(2), 1,
                f.typeId(), PageRequest.of(0, 50)).content().stream().map(AvailableApartmentResponse::apartmentId).toList();
        assertThat(searchable).containsExactly(f.rooms().get(2));

        assertThatThrownBy(() -> reservationService.create(new CreateReservationRequest(
                f.rooms().get(0), arrival, arrival.plusDays(2), 1, null, null), f.email()))
                .isInstanceOf(DomainConflictException.class)
                .satisfies(ex -> assertThat(((DomainConflictException) ex).getCode())
                        .isEqualTo(ApiErrorCode.RESERVATION_UNAVAILABLE));
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into efikas.reservation ("ApartmentId", "ApartmentTypeSnapshotId", "GuestQuantity",
                    "CheckInDate", "CheckOutDate", "NightlyRate", "Status", "CreatedBy", "ConfirmationCode")
                values (?, ?, 1, ?, ?, 80, 'CONFIRMED', ?, ?)
                """, f.rooms().get(1), f.typeId(), arrival, arrival.plusDays(1), f.userId(),
                "T" + UUID.randomUUID().toString().substring(0, 12)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("blocked for a group");

        var quote = groupService.quote(group.groupId(), null);
        assertThat(quote.allAvailable()).isTrue();
        // 2 nights x 80 for room-only plus 2 nights x (80 + 15 breakfast) for the second room.
        assertThat(quote.totalDue()).isEqualByComparingTo("350.00");

        ReservationGroupResponse confirmed = groupService.confirm(group.groupId(),
                new ConfirmReservationGroupRequest(null, null, new BigDecimal("350.00"), group.version()), f.email());

        assertThat(confirmed.status()).isEqualTo(ReservationGroupStatus.CONFIRMED);
        assertThat(confirmed.totalDue()).isEqualByComparingTo("350.00");
        assertThat(confirmed.rooms()).allSatisfy(room -> {
            assertThat(room.reservationId()).isNotNull();
            assertThat(room.reservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        });
        var reservation = reservationService.findById(confirmed.rooms().get(0).reservationId());
        assertThat(reservation.reservationGroupId()).isEqualTo(group.groupId());
        assertThat(reservation.reservationGroupCode()).isEqualTo(group.groupCode());
        assertThat(reservation.contact().getHolderName()).isEqualTo("Group lead " + f.suffix());
        assertThat(countGroupReservations(group.groupId())).isEqualTo(2);
        // Pricing a confirmed group reports the taken rooms instead of failing.
        var afterConfirm = groupService.quote(group.groupId(), null);
        assertThat(afterConfirm.allAvailable()).isFalse();
        assertThat(afterConfirm.rooms()).allMatch(room -> room.problem() != null);
    }

    @Test
    void returnsTheWholeGroupToReviewWhenOneRoomIsNoLongerAvailable() {
        Fixture f = fixture(2);
        LocalDate arrival = LocalDate.now().plusDays(40);
        ReservationGroupResponse group = groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(0), 2, 0, 1, null),
                new GroupRoomRequest(f.rooms().get(1), 2, 0, 1, null))), f.email());
        apartmentService.addUnavailability(f.rooms().get(1), new ApartmentUnavailabilityRequest(
                arrival, arrival, "Water damage"), f.email());

        ReservationGroupResponse review = groupService.confirm(group.groupId(),
                new ConfirmReservationGroupRequest(null, null, null, null), f.email());

        assertThat(review.status()).isEqualTo(ReservationGroupStatus.NEEDS_REVIEW);
        assertThat(review.reviewReason()).contains("Room B " + f.suffix());
        assertThat(review.rooms()).filteredOn(room -> !room.available()).hasSize(1);
        assertThat(countGroupReservations(group.groupId())).isZero();
        // The healthy room stays held for the group while it is reviewed.
        assertThat(reservationService.isBookable(f.rooms().get(0), arrival, arrival.plusDays(2), null)).isFalse();

        Integer brokenRoom = review.rooms().stream().filter(room -> !room.available()).findFirst()
                .orElseThrow().groupRoomId();
        groupService.removeRoom(group.groupId(), brokenRoom, f.email());
        ReservationGroupResponse confirmed = groupService.confirm(group.groupId(),
                new ConfirmReservationGroupRequest(null, null, null, null), f.email());
        assertThat(confirmed.status()).isEqualTo(ReservationGroupStatus.CONFIRMED);
        assertThat(confirmed.reviewReason()).isNull();
        assertThat(countGroupReservations(group.groupId())).isEqualTo(1);
    }

    @Test
    void rollsBackEveryRoomWhenOneReservationCannotBeCreated() {
        Fixture f = fixture(2);
        LocalDate arrival = LocalDate.now().plusDays(50);
        ReservationGroupResponse group = groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(0), 1, 0, 1, null),
                new GroupRoomRequest(f.rooms().get(1), 1, 0, 1, null))), f.email());
        jdbcTemplate.update("update efikas.apartment set \"Active\" = false where \"ApartmentId\" = ?",
                f.rooms().get(1));

        assertThatThrownBy(() -> groupService.confirm(group.groupId(),
                new ConfirmReservationGroupRequest(new BigDecimal("20.00"), null, null, null), f.email()))
                .isInstanceOf(DomainConflictException.class)
                .hasMessageContaining("inactive");
        assertThat(countGroupReservations(group.groupId())).isZero();
        assertThat(groupService.find(group.groupId()).status()).isEqualTo(ReservationGroupStatus.BLOCKED);
    }

    @Test
    void releasesTheBlockOnRequestAndAfterTheDeadline() {
        Fixture f = fixture(2);
        LocalDate arrival = LocalDate.now().plusDays(60);
        ReservationGroupResponse released = groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(0), 1, 0, 1, null))), f.email());
        ReservationGroupResponse expiring = groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(1), 1, 0, 1, null))), f.email());

        assertThatThrownBy(() -> groupService.create(groupRequest(f, arrival, List.of(
                new GroupRoomRequest(f.rooms().get(0), 1, 0, 1, null))), f.email()))
                .isInstanceOf(DomainConflictException.class);

        groupService.release(released.groupId(), new ReleaseReservationGroupRequest("Client chose another hotel"),
                f.email());
        assertThat(groupService.find(released.groupId()).status()).isEqualTo(ReservationGroupStatus.RELEASED);
        assertThat(reservationService.isBookable(f.rooms().get(0), arrival, arrival.plusDays(2), null)).isTrue();

        jdbcTemplate.update("update efikas.reservation_group set \"BlockExpiresAt\" = now() - interval '1 minute' "
                + "where \"ReservationGroupId\" = ?", expiring.groupId());
        assertThat(groupService.releaseExpiredBlocks()).isGreaterThanOrEqualTo(1);
        assertThat(groupService.find(expiring.groupId()).status()).isEqualTo(ReservationGroupStatus.RELEASED);
        assertThat(groupService.find(expiring.groupId()).reviewReason()).isEqualTo("Block deadline expired.");
        assertThat(reservationService.isBookable(f.rooms().get(1), arrival, arrival.plusDays(2), null)).isTrue();
        assertThatThrownBy(() -> groupService.confirm(expiring.groupId(),
                new ConfirmReservationGroupRequest(null, null, null, null), f.email()))
                .hasMessageContaining("open group block");
    }

    private int countGroupReservations(Integer groupId) {
        return jdbcTemplate.queryForObject("select count(*) from efikas.reservation where \"ReservationGroupId\" = ?",
                Integer.class, groupId);
    }

    private static CreateReservationGroupRequest groupRequest(Fixture f, LocalDate arrival, List<GroupRoomRequest> rooms) {
        return new CreateReservationGroupRequest("Seminar " + f.suffix(), "Group lead " + f.suffix(), "+387 65 000 111",
                null, null, arrival, arrival.plusDays(2), null, "Synthetic group", rooms);
    }

    private Fixture fixture(int roomCount) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppUser user = new AppUser();
        user.setName("Group");
        user.setSurname("Agent");
        user.setJmbg(String.format("%013d", Integer.toUnsignedLong(suffix.hashCode()) % 10_000_000_000_000L));
        user.setPasswordHash("not-a-real-password-hash");
        user.setEmail("group-agent-" + suffix + "@example.invalid");
        user.setRole(UserRole.AGENT);
        user.setAddress("Group test address");
        user.setActive(true);
        user = appUserRepository.saveAndFlush(user);
        var type = apartmentTypeService.create(new ApartmentTypeRequest(
                "Group type " + suffix, null, 2, new BigDecimal("80.00")));
        List<Integer> rooms = new java.util.ArrayList<>();
        for (int i = 0; i < roomCount; i++) {
            ApartmentDetailsResponse room = apartmentService.create(new ApartmentRequest(
                    "Room " + (char) ('A' + i) + " " + suffix, "Group address", 1, type.apartmentTypeId()),
                    user.getEmail());
            rooms.add(room.apartmentId());
        }
        return new Fixture(suffix, user.getEmail(), user.getUserId(), type.apartmentTypeId(), rooms);
    }

    private record Fixture(String suffix, String email, Integer userId, Integer typeId, List<Integer> rooms) {
    }
}
