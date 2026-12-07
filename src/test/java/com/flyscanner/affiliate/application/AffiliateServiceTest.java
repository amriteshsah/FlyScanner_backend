package com.flyscanner.affiliate.application;

import com.flyscanner.affiliate.api.PartnerType;
import com.flyscanner.affiliate.persistence.AffiliateClickRepository;
import com.flyscanner.affiliate.persistence.AffiliatePartnerRepository;
import com.flyscanner.affiliate.persistence.OfferAffiliateContextRepository;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AffiliateServiceTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneOffset.UTC);
    private final OfferAffiliateContextRepository offers = mock(OfferAffiliateContextRepository.class);
    private final AffiliatePartnerRepository partners = mock(AffiliatePartnerRepository.class);
    private final AffiliateClickRepository clicks = mock(AffiliateClickRepository.class);
    private final TravelpayoutsLinkClient travelpayouts = mock(TravelpayoutsLinkClient.class);
    private final AffiliateService service = new AffiliateService(
            offers, partners, clicks, travelpayouts, clock, Duration.ofMinutes(5));

    @Test
    void createsSingleUseRedirectForApprovedOta() {
        when(offers.find("offer-1")).thenReturn(Optional.of(context(Instant.parse("2026-12-08T00:00:00Z"))));
        when(partners.findActive("OTA_A")).thenReturn(partner());
        when(travelpayouts.isConfigured()).thenReturn(false);

        var response = service.createClick("offer-1", "OTA_A");

        assertEquals("OTA", response.partnerType().name());
        assertEquals("SEARCH_PAGE", response.linkType().name());
        assertEquals("/api/v1/affiliate-redirects/" + response.clickToken(), response.redirectUrl());
        verify(clicks).save(any(), eq("offer-1"), eq("SABRE"), eq("OTA_A"),
                eq(response.clickToken()), isNull(), contains("travel.example"), eq("SEARCH_PAGE"),
                any(), any());
    }

    @Test
    void rejectsExpiredOfferBeforeCreatingClick() {
        when(offers.find("offer-1")).thenReturn(Optional.of(context(Instant.parse("2026-12-06T00:00:00Z"))));
        assertThrows(IllegalStateException.class, () -> service.createClick("offer-1", "OTA_A"));
        verifyNoInteractions(partners, clicks);
    }

    @Test
    void rejectsAirlineNotMatchingOperatingCarrier() {
        when(offers.find("offer-1")).thenReturn(Optional.of(context(Instant.parse("2026-12-08T00:00:00Z"))));
        when(partners.findActive("AIRLINE_B")).thenReturn(new AffiliatePartner(
                "AIRLINE_B", "Airline B", PartnerType.AIRLINE, "airline.example", "/search",
                false, "DIRECT", "ZZ", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.createClick("offer-1", "AIRLINE_B"));
        verify(clicks, never()).save(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsReplayedOrExpiredClickToken() {
        when(clicks.consumeDestination("token", clock.instant())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.consumeRedirect("token"));
    }

    private OfferAffiliateContext context(Instant expiry) {
        return new OfferAffiliateContext("offer-1", "SABRE", expiry, "BLR", "LHR",
                LocalDate.parse("2027-01-05"), null, "XX", 1, java.util.List.of(), 0, "ECONOMY");
    }

    private AffiliatePartner partner() {
        return new AffiliatePartner("OTA_A", "Test OTA", PartnerType.OTA, "travel.example",
                "/flights/search", false, "DIRECT", null, null, null);
    }
}
