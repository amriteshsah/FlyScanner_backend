# FlyScanner Phase 1 — Airline + OTA affiliate comparison and redirect

## Decision

Use Sabre Flight Shop Lite as the primary flight-shopping source. Add a separate partner layer for approved airline and OTA destinations. Do not scrape live prices or infer a bookable URL from a Sabre offer.

"Both" means both partner categories are eligible for display and outbound redirect. It does not mean every Sabre offer is guaranteed to have two matching destinations or that an airline/OTA price has been independently verified.

## Phase 1 boundaries

Included:
- Sabre offers remain the canonical flight-search results.
- A configurable partner registry distinguishes AIRLINE and OTA.
- Search-page links may be generated only from reviewed partner URL rules.
- Affiliate deep links may be generated only through a partner-approved format/API and only when the offer can be matched with adequate confidence.
- The browser asks FlyScanner for a short-lived redirect token; the browser never supplies a destination URL.
- FlyScanner records a click and returns an HTTP 302 to the validated partner destination.
- UI shows the partner name/type and clearly distinguishes "Search on partner" from a confirmed offer deep link.

Excluded:
- Booking, ticket issuance, payment, PNR creation, seat reservation or fare guarantee.
- Automated scraping of airline/OTA prices, inventory, login-only pages or purchase flows.
- Bypassing robots directives, CAPTCHA, bot controls, access controls or website terms.
- Claiming that a search-page link is a live matched fare.

## Existing repository state

- Backend search endpoint: POST /api/v1/searches.
- FlightSearchService aggregates FlightSupplierAdapter instances and persists FlightSearchResponse.
- FlightOfferResponse contains offerToken, providerCode, itinerary, checkedAt, expiresAt and affiliateRedirectAvailable. Current service sets affiliateRedirectAvailable to false.
- V2 already creates affiliate.click_tracking with offer_token, provider_code, affiliate_sub_id and clicked_at.
- UI currently repeats the search on the details page and its Continue button displays a notice instead of redirecting.
- UI maps backend offer IDs positionally. This is not a stable identity and should be replaced with offerToken when details lookup is implemented.

## Target architecture

React results/details UI
  -> POST /api/v1/searches
  -> Search aggregation (Sabre)
  -> Offer persistence
  -> Partner matching (approved registry + optional partner link API)
  -> GET /api/v1/offers/{offerToken}/partners
  -> POST /api/v1/affiliate-clicks { offerToken, partnerCode }
  <- { clickToken, redirectUrl, partnerName, partnerType, linkType, expiresAt }
  -> browser navigates to redirectUrl
  -> GET /api/v1/affiliate-redirects/{clickToken}
  -> server validates token and destination, records click, responds 302

The redirect URL returned to the browser is a FlyScanner URL, never the third-party URL. The redirect endpoint reads the stored destination URL by opaque click token. Do not implement a generic /redirect?url=... endpoint.

## Partner registry and matching

Each partner is configured with:
- stable partnerCode;
- displayName;
- partnerType AIRLINE or OTA;
- exact lowercase websiteHost;
- fixed searchPath;
- active flag;
- affiliateEnabled flag.

Only partners that have passed manual program/terms review are activated. No open-ended URL templates, arbitrary hostnames, query-string passthrough, or client-provided URLs.

Matching order:
1. Exact offer-specific affiliate deep link returned by a contracted partner API.
2. Partner-approved deep-link API that accepts a validated route/date/passenger payload.
3. Partner search-page link constructed from a fixed, reviewed path and encoded route/date parameters.

The third case is a search-page redirect, not a matched fare. Never show the Sabre fare as the partner's price unless the partner has returned and validated that price for the same itinerary, passenger mix, cabin, currency and point of sale.

Do not treat a carrier code in the itinerary as proof that the carrier sells that itinerary directly. Use an airline destination only when a carrier/operating-carrier mapping and partner route coverage are known. OTA destinations can be selected from the active partner registry.

## API contract

### GET /api/v1/offers/{offerToken}/partners

Returns only active, approved destinations for a valid, unexpired offer.

Response:
{
  "offerToken": "opaque-token",
  "partners": [
    {
      "partnerCode": "PARTNER_CODE",
      "partnerName": "Partner display name",
      "partnerType": "AIRLINE",
      "linkType": "SEARCH_PAGE",
      "displayLabel": "Search on partner",
      "price": null,
      "currency": null,
      "expiresAt": "2026-12-07T10:00:00Z"
    }
  ]
}

A partner-specific price is nullable and must be absent unless obtained from that partner for the same itinerary. Use 404 for unknown offer, 410 for expired offer, and 200 with an empty partners array when no eligible partner exists.

### POST /api/v1/affiliate-clicks

Request:
{
  "offerToken": "opaque-token",
  "partnerCode": "PARTNER_CODE"
}

Response:
{
  "clickToken": "random-opaque-token",
  "redirectUrl": "/api/v1/affiliate-redirects/random-opaque-token",
  "partnerName": "Partner display name",
  "partnerType": "OTA",
  "linkType": "SEARCH_PAGE",
  "expiresAt": "2026-12-07T10:00:00Z"
}

The server must validate offer existence/expiry, partner activation, partner type, route coverage, and generated URL host/path. Do not accept redirectUrl, destinationUrl, affiliateSubId or host from the request. Apply per-IP/user rate limits and store only a random click token in the browser.

### GET /api/v1/affiliate-redirects/{clickToken}

Atomically resolve a non-expired click token, mark it consumed (or otherwise enforce one-time use), record attribution and return 302 Location to the stored destination. Unknown/expired tokens return 404/410. Add no-store and referrer-policy headers. Never redirect to an unvalidated host.

## Persistence migration

V3 adds affiliate.partners and extends affiliate.click_tracking with partner_code, click_token, destination_url and link_type. It intentionally does not seed live partners: partner names, hostnames, affiliate tracking IDs and link formats must come from a verified program agreement, not guesses.

Before production, consider encrypting destination_url at rest if affiliate URLs contain sensitive tracking parameters. Avoid logging full affiliate URLs or query parameters. Store click time, offer token, partner code, provider code, link type, and a non-sensitive attribution ID.

## Code change sequence

Backend:
1. Add V3 migration.
2. Add AffiliatePartner entity/record, PartnerType and PartnerLinkType enums.
3. Add AffiliatePartnerRepository and ClickTrackingRepository using parameterized JDBC.
4. Add PartnerLinkBuilder. Build URI from fixed host/path and individually encoded values. Require HTTPS; reject userinfo, fragments, unexpected ports, host mismatch and non-allowlisted paths.
5. Add PartnerOfferService. Read the offer and itinerary from persisted search tables; calculate eligible airline/OTA partner destinations; call a partner API only where credentials/terms exist.
6. Add AffiliateClickService. Generate a cryptographically random token (at least 128 bits), persist destination and expiry before returning a FlyScanner redirect URL.
7. Add AffiliateController endpoints above.
8. Add tests for unknown/expired offers, inactive partners, unsupported route, malformed URLs, host mismatch, token replay and click attribution.
9. Keep affiliateRedirectAvailable false unless at least one eligible destination can actually be generated. It means a redirect exists, not that a booking is guaranteed.

Frontend:
1. Extend BackendOffer with no required breaking fields; add partner options DTO.
2. Replace positional offer identity with offerToken-based lookup.
3. Add getOfferPartners and createAffiliateClick API functions.
4. Render airline and OTA destinations as separate provider choices.
5. On click, request a click token and navigate only to the returned FlyScanner redirectUrl. Do not open arbitrary URLs returned from search results.
6. Distinguish "Search on partner" from "Continue with matched offer"; display fare differences only when independently returned and validated.
7. Preserve mock mode with redirect controls disabled and explicit demo messaging.

## Acceptance criteria

- Sabre search still works when partner services are unavailable.
- A provider/partner outage never fails the base search.
- A user cannot submit an arbitrary redirect URL.
- No expired offer can create a new click.
- Unknown, expired, replayed or tampered click tokens do not redirect.
- Only active reviewed partners appear.
- Airline and OTA are both supported, but a missing category is not fabricated.
- Every outbound click is attributed to one offer and one partner.
- UI never presents a generic partner search URL as a confirmed bookable fare.
- No ticketing/payment/booking operation is invoked.

## Configuration and rollout

Use environment/secret-manager values for partner API credentials and affiliate markers. Never commit credentials or live partner IDs. Add per-partner timeouts, rate limits, circuit breakers and feature flags. Start with one contracted OTA and one contracted airline partner, validate attribution in sandbox/staging, then enable the registry entries independently. Keep partner matching fail-open so Sabre search remains available.

## Important provider-policy note

Sabre Flight Shop Lite is a shopping/content API; do not assume it supplies a universal affiliate checkout URL. Travelpayouts or other affiliate programs must be reviewed brand-by-brand. In particular, do not combine a provider's restricted search API with Sabre unless the relevant written terms explicitly allow it. A link-generation product and its search API can have different terms. Public-web crawling is limited to sites and data for which automated access and reuse are expressly permitted.
