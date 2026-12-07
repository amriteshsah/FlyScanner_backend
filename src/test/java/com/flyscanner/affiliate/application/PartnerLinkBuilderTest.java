package com.flyscanner.affiliate.application;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PartnerLinkBuilderTest {
    private final PartnerLinkBuilder builder = new PartnerLinkBuilder();

    @Test
    void createsEncodedHttpsSearchUrlForConfiguredPartner() {
        AffiliatePartner partner = new AffiliatePartner(
                "TEST_OTA", "Test OTA", com.flyscanner.affiliate.api.PartnerType.OTA,
                "travel.example", "/flights/search", false, "DIRECT", null, null, null);

        var uri = builder.buildSearchUri(partner, Map.of(
                "origin", "BLR", "destination", "LHR",
                "departureDate", LocalDate.parse("2027-01-05").toString(),
                "adults", "2", "infants", "1", "cabinClass", "ECONOMY"));

        assertEquals("https", uri.getScheme());
        assertEquals("travel.example", uri.getHost());
        assertEquals("/flights/search", uri.getPath());
        assertEquals("BLR", org.springframework.web.util.UriComponentsBuilder.fromUri(uri)
                .build().getQueryParams().getFirst("origin"));
        assertEquals("LHR", org.springframework.web.util.UriComponentsBuilder.fromUri(uri)
                .build().getQueryParams().getFirst("destination"));
    }

    @Test
    void rejectsPartnerHostContainingPortOrPath() {
        AffiliatePartner partner = new AffiliatePartner(
                "BAD", "Bad", com.flyscanner.affiliate.api.PartnerType.OTA,
                "travel.example:443/evil", "/search", false, "DIRECT", null, null, null);

        assertThrows(IllegalArgumentException.class,
                () -> builder.buildSearchUri(partner, Map.of("origin", "BLR")));
    }

    @Test
    void rejectsAbsoluteOrTraversalSearchPath() {
        AffiliatePartner absolute = new AffiliatePartner(
                "BAD", "Bad", com.flyscanner.affiliate.api.PartnerType.OTA,
                "travel.example", "https://evil.example", false, "DIRECT", null, null, null);
        AffiliatePartner traversal = new AffiliatePartner(
                "BAD", "Bad", com.flyscanner.affiliate.api.PartnerType.OTA,
                "travel.example", "/search/../checkout", false, "DIRECT", null, null, null);

        assertThrows(IllegalArgumentException.class,
                () -> builder.buildSearchUri(absolute, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> builder.buildSearchUri(traversal, Map.of()));
    }
}
