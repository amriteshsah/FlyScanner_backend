package com.flyscanner.affiliate.application;

import com.flyscanner.affiliate.api.PartnerType;

public record AffiliatePartner(
        String partnerCode,
        String displayName,
        PartnerType partnerType,
        String websiteHost,
        String searchPath,
        boolean affiliateEnabled,
        String linkProvider,
        String carrierCode,
        String affiliateParameterName,
        String affiliateMarker
) {}
