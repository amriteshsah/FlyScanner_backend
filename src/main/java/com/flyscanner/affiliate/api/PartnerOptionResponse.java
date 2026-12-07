package com.flyscanner.affiliate.api;

import java.time.Instant;

public record PartnerOptionResponse(
        String partnerCode,
        String partnerName,
        PartnerType partnerType,
        PartnerLinkType linkType,
        String displayLabel,
        Instant offerExpiresAt
) {}
