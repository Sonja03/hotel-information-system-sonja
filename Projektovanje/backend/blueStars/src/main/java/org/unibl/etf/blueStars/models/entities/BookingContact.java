package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.requests.BookingContactRequest;

import java.time.LocalTime;

@Embeddable
@Getter
@NoArgsConstructor
public class BookingContact {
    @Enumerated(EnumType.STRING)
    @Column(name = "\"BookingSource\"", length = 24)
    private BookingSource source;
    @Column(name = "\"BookingHolder\"", length = 120)
    private String holderName;
    @Column(name = "\"BookingPhone\"", length = 40)
    private String phone;
    @Column(name = "\"BookingEmail\"", length = 160)
    private String email;
    @Column(name = "\"PayerName\"", length = 120)
    private String payerName;
    @Column(name = "\"ExternalReference\"", length = 80)
    private String externalReference;
    @Column(name = "\"ExpectedArrival\"")
    private LocalTime expectedArrival;
    @Column(name = "\"ExpectedDeparture\"")
    private LocalTime expectedDeparture;
    @Column(name = "\"SpecialRequests\"", length = 300)
    private String specialRequests;
    @Column(name = "\"RateOverrideReason\"", length = 150)
    private String rateOverrideReason;

    public BookingContact(BookingContactRequest request) {
        source = request.source();
        holderName = trim(request.holderName());
        phone = trim(request.phone());
        email = trim(request.email());
        payerName = trim(request.payerName());
        externalReference = trim(request.externalReference());
        expectedArrival = request.expectedArrival();
        expectedDeparture = request.expectedDeparture();
        specialRequests = trim(request.specialRequests());
        rateOverrideReason = trim(request.rateOverrideReason());
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
