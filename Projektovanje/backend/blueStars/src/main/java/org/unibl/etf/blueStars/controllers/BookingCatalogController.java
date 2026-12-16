package org.unibl.etf.blueStars.controllers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.unibl.etf.blueStars.configs.OpenApiConfig;
import org.unibl.etf.blueStars.models.responses.BookingCatalogResponse;
import org.unibl.etf.blueStars.services.BookingCatalogService;

@RestController
@RequestMapping("/api/v1/booking-catalog")
@RequiredArgsConstructor
@Tag(name = "Booking catalog")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class BookingCatalogController {
    private final BookingCatalogService bookingCatalogService;

    @GetMapping
    public BookingCatalogResponse activeCatalog() {
        return bookingCatalogService.activeCatalog();
    }
}
