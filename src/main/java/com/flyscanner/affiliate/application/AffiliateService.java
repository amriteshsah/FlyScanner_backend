package com.flyscanner.affiliate.application;

import com.flyscanner.affiliate.api.AffiliateClickResponse;
import com.flyscanner.affiliate.api.PartnerLinkType;
import com.flyscanner.affiliate.api.PartnerOptionResponse;
import com.flyscanner.affiliate.api.PartnerType;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AffiliateService {
    private final OfferAffiliateContextRepository offers;
    private final AffiliatePartnerRepository partners;
    private final AffiliateClickRepository clicks;
    private final PartnerLinkBuilder builder = new PartnerLinkBuilder();
    private final TravelpayoutsLinkClient travelpayouts;
    private final Clock clock;
    private final Duration clickTtl;
    private final SecureRandom random = new SecureRandom();

    public AffiliateService(OfferAffiliateContextRepository offers, AffiliatePartnerRepository partners,
            AffiliateClickRepository clicks, TravelpayoutsLinkClient travelpayouts, Clock clock,
            @Value("${flyscanner.affiliate.click-ttl:5m}") Duration clickTtl) {
        this.offers = offers; this.partners = partners; this.clicks = clicks;
        this.travelpayouts = travelpayouts; this.clock = clock; this.clickTtl = clickTtl;
    }

    public List<PartnerOptionResponse> listPartners(String offerToken) {
        OfferAffiliateContext offer = requireOffer(offerToken);
        return partners.findEligible(offer.carrierCode()).stream()
                .map(partner -> {
                    boolean affiliateAvailable = partner.affiliateEnabled()
                            && ("TRAVELPAYOUTS".equalsIgnoreCase(partner.linkProvider())
                                ? travelpayouts.isConfigured()
                                : partner.affiliateParameterName() != null && !partner.affiliateParameterName().isBlank()
                                    && partner.affiliateMarker() != null && !partner.affiliateMarker().isBlank());
                    return new PartnerOptionResponse(partner.partnerCode(), partner.displayName(),
                            partner.partnerType(), affiliateAvailable
                            ? PartnerLinkType.AFFILIATE_DEEP_LINK : PartnerLinkType.SEARCH_PAGE,
                            affiliateAvailable ? "Continue to partner" : "Search on partner",
                            offer.expiresAt());
                })
                .toList();
    }

    @Transactional
    public AffiliateClickResponse createClick(String offerToken, String partnerCode) {
        OfferAffiliateContext offer = requireOffer(offerToken);
        AffiliatePartner partner = partners.findActive(partnerCode);
        if (partner.partnerType() == PartnerType.AIRLINE
                && (partner.carrierCode() == null || !partner.carrierCode().equalsIgnoreCase(offer.carrierCode()))) {
            throw new IllegalArgumentException("This airline does not operate the selected offer.");
        }

        Map<String, String> criteria = new LinkedHashMap<>(offer.searchCriteria());
        String affiliateSubId = "fs-" + UUID.randomUUID();
        URI destination = builder.buildSearchUri(partner, criteria);
        String finalUrl = destination.toString();
        PartnerLinkType linkType = PartnerLinkType.SEARCH_PAGE;
        if (partner.affiliateEnabled() && "TRAVELPAYOUTS".equalsIgnoreCase(partner.linkProvider())) {
            try {
                finalUrl = travelpayouts.createAffiliateLink(finalUrl, affiliateSubId);
                validateTravelpayoutsUrl(finalUrl);
                linkType = PartnerLinkType.AFFILIATE_DEEP_LINK;
            } catch (RuntimeException unavailable) {
                // The original approved brand URL remains usable if link conversion is unavailable.
                linkType = PartnerLinkType.SEARCH_PAGE;
                affiliateSubId = null;
            }
        } else if (partner.affiliateEnabled()) {
            String parameter = partner.affiliateParameterName();
            String marker = partner.affiliateMarker();
            if (parameter != null && marker != null && !parameter.isBlank() && !marker.isBlank()) {
                if (!parameter.matches("[A-Za-z][A-Za-z0-9_-]{0,79}")) {
                    throw new IllegalStateException("Direct affiliate parameter is invalid.");
                }
                criteria.put(parameter, marker);
                finalUrl = builder.buildSearchUri(partner, criteria).toString();
                linkType = PartnerLinkType.AFFILIATE_DEEP_LINK;
            }
        }

        Instant now = clock.instant();
        Instant expiry = now.plus(clickTtl);
        if (expiry.isAfter(offer.expiresAt())) expiry = offer.expiresAt();
        String token = randomToken();
        clicks.save(UUID.randomUUID(), offerToken, offer.providerCode(), partnerCode,
                token, affiliateSubId, finalUrl, linkType.name(), now, expiry);
        return new AffiliateClickResponse(token, "/api/v1/affiliate-redirects/" + token,
                partner.displayName(), partner.partnerType(), linkType, expiry);
    }

    @Transactional
    public URI consumeRedirect(String token) {
        var destination = clicks.consumeDestination(token, clock.instant())
                .orElseThrow(() -> new IllegalArgumentException("Affiliate redirect token is invalid, expired or already used."));
        URI uri = URI.create(destination.url());
        String host = uri.getHost();
        boolean approvedHost = "TRAVELPAYOUTS".equalsIgnoreCase(destination.linkProvider())
                ? host != null && (host.equals("tp.st") || host.endsWith(".tp.st"))
                : host != null && host.equalsIgnoreCase(destination.approvedHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null
                || uri.getFragment() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                || !approvedHost) {
            throw new IllegalStateException("Stored affiliate destination failed host validation.");
        }
        return uri;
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
                || uri.getUserInfo() != null || uri.getFragment() != null
                || !(host.equals("tp.st") || host.endsWith(".tp.st"))) {
            throw new IllegalStateException("Travelpayouts returned an unexpected redirect host.");
        }
    }
}
