package com.flyscanner.affiliate.api;

import java.time.Instant;

public record AffiliateClickResponse(
        String clickToken,
        String redirectUrl,
        String partnerName,
        PartnerType partnerType,
        PartnerLinkType linkType,
        Instant expiresAt
) {}
