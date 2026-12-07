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

## Implementation status (current feature branch)

Implemented in the backend branch:
- V3 partner registry and affiliate click-token columns, including token expiry and consumed timestamp.
- `PartnerType`, `PartnerLinkType`, partner option and click request/response DTOs.
- JDBC repositories for eligible partner lookup, offer itinerary context, persisted offer lookup and click-token consumption.
- `PartnerLinkBuilder` for HTTPS URLs from an exact configured hostname and fixed path.
- `TravelpayoutsLinkClient` integration hook, configured through environment variables, with fallback to the approved partner search URL if link conversion fails.
- Affiliate partner listing, click creation and single-use HTTP 302 redirect endpoints.
- Stable offer-token-based details lookup endpoint.
- Unit tests for URL safety, affiliate service behavior and Travelpayouts configuration; migration and one-time click tests.

Implemented in the UI branch:
- Partner API client, partner choice UI for airline and OTA destinations, click-token request, and navigation only through the FlyScanner redirect endpoint.
- Details page loads persisted backend offers by stable offer token.
- Playwright flow test for partner selection and redirect.

Not implemented / not verified yet:
- No automated public-web crawler or robots/terms discovery service is included. The registry is manually populated only after access and reuse permission are reviewed. A crawler must be a separate opt-in component with a domain allowlist, robots/terms checks, crawl-rate limits, and source provenance before it is enabled.
- No live airline or OTA partner records are seeded. The partner registry is intentionally empty until exact brand programs, hostnames, query formats, and attribution rules are approved.
- Travelpayouts API request/response contract and shortened-link host must be verified with a real approved account and sandbox response before production. A partner link generation endpoint does not establish brand-program access.
- No live provider end-to-end test, CI run, Maven build, TypeScript build or Playwright run has been completed in this environment.

## Code change sequence

Remaining backend work:
1. Add controller-level validation and API integration tests for 404/410, rate limiting, click replay, redirect headers and destination host validation.
2. Verify Travelpayouts wire contract with an approved account and mock HTTP server; set explicit HTTP timeouts and per-brand error handling.
3. Add an operator-only partner onboarding/admin workflow and seed only approved partners.
4. Add domain-specific direct airline URL templates and OTA brand URL formats after written approval.
5. Add a separately gated, allowlisted permitted-public-source discovery service only if it is needed and authorized.
6. Keep base Sabre search fail-open when affiliate partner lookup is unavailable.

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
