package com.flyscanner.affiliate.application;

import com.flyscanner.affiliate.api.AffiliateClickResponse;
import com.flyscanner.affiliate.api.PartnerLinkType;
import com.flyscanner.affiliate.api.PartnerOptionResponse;
import com.flyscanner.affiliate.persistence.AffiliateClickRepository;
import com.flyscanner.affiliate.persistence.AffiliatePartnerRepository;
import com.flyscanner.affiliate.persistence.OfferAffiliateContextRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class AffiliateService {
    private final OfferAffiliateContextRepository offers;
    private final AffiliatePartnerRepository partners;
    private final AffiliateClickRepository clicks;
    private final PartnerLinkBuilder builder;
    private final TravelpayoutsLinkClient travelpayouts;
    private final Clock clock;
    private final Duration clickTtl;
    private final SecureRandom random = new SecureRandom();

    public AffiliateService(OfferAffiliateContextRepository offers, AffiliatePartnerRepository partners,
            AffiliateClickRepository clicks, TravelpayoutsLinkClient travelpayouts, Clock clock,
            @Value("${flyscanner.affiliate.click-ttl:5m}") Duration clickTtl) {
        this.offers = offers; this.partners = partners; this.clicks = clicks;
        this.travelpayouts = travelpayouts; this.clock = clock; this.clickTtl = clickTtl;
        this.builder = new PartnerLinkBuilder();
    }

    public List<PartnerOptionResponse> listPartners(String offerToken) {
        OfferAffiliateContext offer = requireOffer(offerToken);
        return partners.findEligible(offer.carrierCode()).stream()
                .map(partner -> {
                    boolean networkLinkAvailable = partner.affiliateEnabled()
                            && (!"TRAVELPAYOUTS".equalsIgnoreCase(partner.linkProvider()) || travelpayouts.isConfigured());
                    return new PartnerOptionResponse(partner.partnerCode(), partner.displayName(),
                            partner.partnerType(), networkLinkAvailable
                            ? PartnerLinkType.AFFILIATE_DEEP_LINK : PartnerLinkType.SEARCH_PAGE,
                            networkLinkAvailable ? "Continue to partner" : "Search on partner",
                            offer.expiresAt());
                })
                .toList();
    }

    @Transactional
    public AffiliateClickResponse createClick(String offerToken, String partnerCode) {
        OfferAffiliateContext offer = requireOffer(offerToken);
        AffiliatePartner partner = partners.findActive(partnerCode);
        if (partner.partnerType() == com.flyscanner.affiliate.api.PartnerType.AIRLINE
                && (partner.carrierCode() == null || !partner.carrierCode().equalsIgnoreCase(offer.carrierCode()))) {
            throw new IllegalArgumentException("This airline does not operate the selected offer.");
        }

        URI destination = builder.buildSearchUri(partner, offer.searchCriteria());
        String finalUrl = destination.toString();
        PartnerLinkType linkType = PartnerLinkType.SEARCH_PAGE;
        if (partner.affiliateEnabled() && "TRAVELPAYOUTS".equalsIgnoreCase(partner.linkProvider())) {
            try {
                finalUrl = travelpayouts.createAffiliateLink(finalUrl, "fs-" + UUID.randomUUID());
                validateTravelpayoutsUrl(finalUrl);
                linkType = PartnerLinkType.AFFILIATE_DEEP_LINK;
            } catch (RuntimeException unavailable) {
                // Affiliate link conversion is optional; preserve the approved direct search destination.
                linkType = PartnerLinkType.SEARCH_PAGE;
            }
        } else if (partner.affiliateEnabled()) {
            // Direct affiliate URLs must be configured as reviewed partner-specific search paths.
            linkType = PartnerLinkType.AFFILIATE_DEEP_LINK;
        }

        Instant now = clock.instant();
        Instant expiry = now.plus(clickTtl);
        if (expiry.isAfter(offer.expiresAt())) expiry = offer.expiresAt();
        String token = randomToken();
        clicks.save(UUID.randomUUID(), offerToken, offer.providerCode(), partnerCode,
                token, finalUrl, linkType.name(), now, expiry);
        return new AffiliateClickResponse(token, "/api/v1/affiliate-redirects/" + token,
                partner.displayName(), partner.partnerType(), linkType, expiry);
    }

    @Transactional
    public URI consumeRedirect(String token) {
        return clicks.consumeDestination(token, clock.instant()).map(URI::create)
                .orElseThrow(() -> new IllegalArgumentException("Affiliate redirect token is invalid, expired or already used."));
    }

    private OfferAffiliateContext requireOffer(String token) {
        OfferAffiliateContext offer = offers.find(token)
                .orElseThrow(() -> new IllegalArgumentException("Flight offer was not found."));
        if (!offer.expiresAt().isAfter(clock.instant())) {
            throw new IllegalStateException("Flight offer has expired. Search again before continuing.");
        }
        return offer;
    }

    private String randomToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void validateTravelpayoutsUrl(String value) {
        URI uri = URI.create(value);
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                || !(host.equals("tp.st") || host.endsWith(".tp.st"))) {
            throw new IllegalStateException("Travelpayouts returned an unexpected redirect host.");
        }
    }
}
