package com.flyscanner.affiliate.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAffiliateClickRequest(
        @NotBlank @Size(max = 36) String offerToken,
        @NotBlank @Size(max = 40) String partnerCode
) {}
