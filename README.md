# FlyScanner Backend

Java 21 / Spring Boot backend foundation for FlyScanner.

The first release is a modular monolith: one deployable Spring Boot application with explicit business boundaries. This keeps the initial platform inexpensive while allowing the flight-search module to be extracted when measured demand justifies it.

## Current scope

- Spring Boot 4.1.2 and Java 21
- Spring MVC REST API, Actuator health probes and Swagger UI / OpenAPI documentation
- Email OTP-only authentication for standard traveler accounts with opaque bearer sessions
- H2 in-memory database for default local development
- PostgreSQL profile retained for compatibility testing and deployment
- Flyway migrations shared across database profiles
- Correlation IDs and Problem Details API errors
- Docker Compose for PostgreSQL parity testing
- GitHub Actions build and test workflow
- Initial account, search, affiliate, alert and notification module boundaries
- \`POST /api/v1/searches\` with request validation and a mock supplier adapter
- Canonical offer response, provider status and partial-failure model
- Bounded supplier-search executor with configurable provider timeout

No real flight supplier, affiliate partner or AWS resources are connected yet. Email login uses configurable SMTP delivery. Mock fares and schedules are synthetic and not bookable.

Sabre Flight Shop Lite Sandbox integration is being developed on `feature/sabre-flightshop-lite`. It is opt-in and disabled in the default local profile. See [`docs/sabre-flightshop-lite.md`](docs/sabre-flightshop-lite.md) for credentials and setup.

## Prerequisites

- JDK 21
- Maven 3.9+
- Docker Desktop / Docker Engine with Compose plugin (only needed for PostgreSQL parity run)

## Run locally with H2 (default)

No PostgreSQL installation or Docker container is required for the normal Phase 1 local development workflow.

\`\`\`bash
mvn spring-boot:run
\`\`\`

Spring Boot uses the \`local\` profile by default and creates an in-memory H2 database. The database is recreated when the JVM starts.

### Open the H2 database console

While the application is running with the local profile, open:

- URL: http://localhost:8080/h2-console
- JDBC URL: jdbc:h2:mem:flyscanner;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE
- User name: sa
- Password: leave blank

The H2 console is enabled only in application-local.yml. Do not enable it in production or expose it outside your local machine.

### Open Swagger UI

Start the backend with the default `local` profile, then open:

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- OpenAPI YAML: http://localhost:8080/v3/api-docs.yaml

Swagger UI includes the account, flight-search and price-alert endpoints. Use the **Authorize** control and enter the access token returned after email OTP verification to try protected profile and price-alert operations. The HTTP bearer scheme adds the `Bearer` prefix automatically.

The docs endpoints are enabled by default only in the `local` profile. In another profile they remain disabled unless `SWAGGER_ENABLED=true` is configured. Keep API documentation disabled in production unless there is an approved access-control policy for it.

The local profile allows browser requests from `http://localhost:*`, `http://127.0.0.1:*` and GitHub Codespaces forwarded origins matching `https://*.app.github.dev`. CORS is not wildcard-enabled for arbitrary origins. For a deployed environment, set `FLYSCANNER_CORS_ALLOWED_ORIGIN_PATTERNS` to a comma-separated allow-list of trusted frontend origins (and separately decide whether Swagger should be enabled). Swagger's OpenAPI server URL is relative so requests use the same HTTPS origin as the documentation page.

Check health and API:

\`\`\`bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/health/readiness
curl http://localhost:8080/api/v1/system/info
\`\`\`

Run a one-way search (use a date in the future):

\`\`\`bash
curl -X POST http://localhost:8080/api/v1/searches \\
  -H "Content-Type: application/json" \\
  -d '{
    "tripType": "ONE_WAY",
    "legs": [
      { "origin": "BLR", "destination": "DXB", "departureDate": "2027-01-15" }
    ],
    "passengers": { "adults": 1, "childrenAges": [], "infants": 0 },
    "cabinClass": "ECONOMY",
    "currency": "INR",
    "market": "IN",
    "locale": "en-IN"
  }'
\`\`\`

## Verify persisted data in H2

Each successful call to `POST /api/v1/searches` now stores the search request and returned offer snapshot in the local H2 database within one transaction.

Core search tables:

| Table | Stored data |
|---|---|
| `search.flight_searches` | Search header, passengers, market, cabin and outcome |
| `search.flight_legs` | Outbound and return route legs |
| `search.search_children` | Child age values supplied with the search |
| `search.provider_search_statuses` | Supplier status, latency and message |
| `search.flight_offers` | Price, currency, provider, stops and expiry |
| `search.flight_journeys` | Journey details for each offer |
| `search.flight_segments` | Individual flight segments |

Additional module tables include `account.users`, `account.email_login_otps`, `account.email_login_otp_locks`, `account.saved_flights`, `affiliate.click_tracking`, `alerts.price_alerts` and `notifications.notification_history`. OTP challenges and saved-flight associations are populated by their respective authenticated account flows.

Use these queries in H2 Console:

```sql
-- List all application tables
SELECT TABLE_SCHEMA, TABLE_NAME
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_SCHEMA IN ('account', 'search', 'affiliate', 'alerts', 'notifications')
ORDER BY TABLE_SCHEMA, TABLE_NAME;

-- Recent searches
SELECT * FROM search.flight_searches
ORDER BY created_at DESC;

-- Offers returned for each search
SELECT search_id, offer_token, provider_code, price_amount, price_currency,
       stop_count, total_duration_minutes, checked_at, expires_at
FROM search.flight_offers
ORDER BY created_at DESC, price_amount;

-- Flight segments for an offer
SELECT * FROM search.flight_segments
WHERE offer_token = '<copy an offer_token from search.flight_offers>'
ORDER BY leg_number, segment_number;

-- Provider outcome for each search
SELECT * FROM search.provider_search_statuses
ORDER BY search_id;
```

The local H2 database is in-memory. Data is cleared when the backend JVM stops. Search persistence is implemented for the current mock supplier; before retaining real supplier responses, confirm the supplier's data-storage and retention terms.

## Account authentication and price alerts

The account and price-alert APIs are available in the current foundation branch.

### Standard-user email OTP sign-in and auto-registration

Standard traveler accounts use email OTP only. The same flow signs in existing users and creates a new account for an unregistered email after successful verification. There is no public standard-user password login, password registration or password-reset route.

```bash
# Request a sign-in code. This does not create an account.
curl -X POST http://localhost:8080/api/v1/auth/otp/request \
  -H "Content-Type: application/json" \
  -d '{"email":"traveler@example.com"}'

# Verify the six-digit code sent to that email.
curl -X POST http://localhost:8080/api/v1/auth/otp/verify \
  -H "Content-Type: application/json" \
  -d '{"email":"traveler@example.com","code":"123456"}'
```

The verify response returns an opaque bearer access token and onboarding metadata:
- `isNewUser` indicates whether this verification created the account.
- `profileCompleted` indicates whether optional traveler profile onboarding is complete.

For a new email, the account row is inserted only after successful OTP verification. A display name derived from the email address is used initially; the user can add a full name and other details later. Existing standard accounts continue to sign in with OTP and are not marked as new.

OTP request and resend endpoints accept an email address only:
- `POST /api/v1/auth/otp/request` with `{"email":"traveler@example.com"}`
- `POST /api/v1/auth/otp/resend` with `{"email":"traveler@example.com"}`
- `POST /api/v1/auth/otp/verify` with `{"email":"traveler@example.com","code":"123456"}`

The request and resend endpoints return `202 Accepted` with `expiresAt` and `resendAvailableAt`. A code expires **5 minutes** after issue. A replacement code can be sent after a **3-minute** cooldown. The previous code is replaced when a resend succeeds. Each challenge permits up to five incorrect verification attempts; the challenge is then invalidated. A successful code is consumed atomically and cannot be reused. OTP hashes use HMAC-SHA-256 with a server-only secret; raw codes are not returned by the API or stored in the database.

For privacy, the request/resend response message is the same for eligible and ineligible addresses. An OTP may be sent to a new email address because successful verification is what establishes ownership and creates the account.

### SMTP configuration

Configure SMTP before enabling standard-user email OTP in a shared/deployed environment:

| Environment variable | Purpose |
|---|---|
| `SMTP_HOST` | SMTP server hostname |
| `SMTP_PORT` | SMTP server port (default 587) |
| `SMTP_USERNAME` | SMTP account username |
| `SMTP_PASSWORD` | SMTP account password or app password |
| `SMTP_AUTH` | Enable SMTP authentication (default true) |
| `SMTP_STARTTLS` | Enable STARTTLS (default true) |
| `MAIL_FROM` | Verified sender address |
| `FLYSCANNER_OTP_HMAC_SECRET` | Private random secret of at least 32 bytes used to HMAC OTP values |

The local profile contains a development-only fallback HMAC secret for local testing. Set `FLYSCANNER_OTP_HMAC_SECRET` to a unique secret in every shared/deployed environment; do not reuse the local fallback and do not commit the production value. Keep SMTP and HMAC secrets in the deployment's secret manager/environment configuration.

### Current profile and optional onboarding

Use the returned bearer token on protected endpoints:

```bash
curl http://localhost:8080/api/v1/auth/me \
  -H "Authorization: Bearer <access-token>"
```

All traveler profile fields are optional. Omit any field you do not want to update. Sending an empty JSON object completes onboarding without adding profile details, which supports the UI's **Skip for now** action.

```bash
curl -X PATCH http://localhost:8080/api/v1/auth/me \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Test Traveler","phoneNumber":"+919876543210"}'
```

The profile response includes `profileCompleted`. The standard UI uses it to show first-time onboarding; users can update the details again from their account profile page.

### Admin authentication foundation

Standard-user password login has been removed from the public API and UI. The backend retains a role-gated password verification method for a future Admin portal. That method only verifies the password first factor for an `ADMIN` account; it does not issue a session. A future Admin authentication endpoint must add its own email OTP second factor before granting access. Do not expose the Admin verifier directly from the standard-user login route.


### Create, list and deactivate price alerts

```bash
curl -X POST http://localhost:8080/api/v1/alerts \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{
    "origin":"BLR",
    "destination":"DXB",
    "tripType":"ONE_WAY",
    "departureDate":"2027-03-15",
    "returnDate":null,
    "targetPrice":8500.00,
    "currency":"INR",
    "market":"IN"
  }'

curl http://localhost:8080/api/v1/alerts \
  -H "Authorization: Bearer <access-token>"

curl -X PATCH http://localhost:8080/api/v1/alerts/<alert-id>/deactivate \
  -H "Authorization: Bearer <access-token>"
```

Alerts are private to the authenticated user. Listing and deactivation always scope by both alert ID and owner ID.

### Logout

```bash
curl -X POST http://localhost:8080/api/v1/auth/logout \
  -H "Authorization: Bearer <access-token>"
```

The token is revoked immediately. Use login to issue a new token.

### Security and current limitations

- Public endpoints: email OTP request/resend/verify, flight search and health/system-info endpoints.
- Protected endpoints: current account profile, logout and all price-alert operations.
- Password hashing uses BCrypt. Never log or persist submitted passwords.
- Email OTP values are cryptographically random six-digit codes, valid for five minutes, stored only as HMAC-SHA-256 hashes, limited to five failed attempts and single-use on successful verification.
- OTP request/resend is throttled per email address with a three-minute server-side cooldown. Add IP/network-level rate limiting at the edge before public launch.
- Access tokens are opaque bearer tokens, expire after 12 hours and are stored only as SHA-256 hashes.
- H2 console remains local-development-only.
- Add production HTTPS, IP/network-level OTP request rate limiting and broader account abuse controls, CORS allow-list configuration and a refresh-token/device-session policy before public launch. SMTP delivery and a production HMAC secret must be configured before enabling OTP login for users.
- Price-alert records are persisted, but scheduled supplier checks and email/push notifications are not yet implemented. No automatic price monitoring is running yet.

## Run PostgreSQL compatibility check

The \`postgres\` Spring profile is retained and is used by Docker Compose. This lets us verify the same Flyway migrations and application against PostgreSQL before Phase 1 is closed.

\`\`\`bash
docker compose up --build
\`\`\`

Alternatively, start PostgreSQL only:

\`\`\`bash
docker compose up -d postgres
\`\`\`

Then run the app using PostgreSQL:

\`\`\`bash
SPRING_PROFILES_ACTIVE=postgres mvn spring-boot:run
\`\`\`

PowerShell:

\`\`\`powershell
$env:SPRING_PROFILES_ACTIVE = "postgres"
mvn spring-boot:run
\`\`\`

Default local PostgreSQL connection settings can be overridden using \`DB_URL\`, \`DB_USERNAME\` and \`DB_PASSWORD\`.

## Build and test

\`\`\`bash
mvn clean verify
\`\`\`

## Database profile rules

| Profile | Database | Intended use |
|---|---|---|
| \`local\` (default) | H2 in-memory, PostgreSQL compatibility mode | Fast local Phase 1 development |
| \`postgres\` | PostgreSQL | Migration compatibility checks and later deployment |

Important:

1. H2 is for local development only, not staging or production.
2. H2 in-memory contents disappear when the JVM stops.
3. Keep Flyway as the only schema migration mechanism.
4. Prefer portable SQL and avoid H2-only syntax.
5. PostgreSQL-specific features must be verified against the real PostgreSQL profile.
6. Before moving to production, run the full integration suite against the selected PostgreSQL version.
7. Do not copy H2 database files into PostgreSQL. Use versioned Flyway migrations and an explicit data export/import process if development data must be retained.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| \`SERVER_PORT\` | \`8080\` | HTTP port |
| \`SPRING_PROFILES_ACTIVE\` | \`local\` by default | Select \`local\` or \`postgres\` |
| \`DB_URL\` | local PostgreSQL URL in postgres profile | JDBC URL override |
| \`DB_USERNAME\` | \`flyscanner\` | PostgreSQL user |
| \`DB_PASSWORD\` | local-only value | PostgreSQL password |
| \`DB_POOL_MAX_SIZE\` | \`5\` | Hikari maximum pool |
| \`flyscanner.search.provider-timeout\` | \`3s\` | Per-provider response budget |
| \`flyscanner.search.executor.core-size\` | \`2\` | Supplier executor core threads |
| \`flyscanner.search.executor.max-size\` | \`8\` | Supplier executor maximum threads |
| \`flyscanner.search.executor.queue-capacity\` | \`32\` | Supplier executor queue limit |

Local Compose credentials are only for development. Never reuse them in shared environments.

## API documentation

Interactive endpoint documentation is available through Swagger UI when enabled (see the local setup section above). The OpenAPI definition is generated from the Spring MVC controllers and request/response models.

See `docs/architecture/flight-search-api.md` for flight-search request rules, response status semantics and limitations.

## Architecture rules

1. Keep controllers thin; business behaviour belongs in application/domain code.
2. Keep the application stateless.
3. Each module owns its data and migrations.
4. Never accept arbitrary redirect URLs from the browser.
5. Apply independent supplier timeouts, concurrency and rate limits when real providers are added.
6. Keep provider credentials out of source control and frontend code.
7. Treat flight offers as transient supplier data, subject to freshness and storage terms.
8. Add infrastructure only when a measured requirement justifies its cost.


## Affiliate redirect (Phase 1)

Affiliate destinations are controlled by the approved `affiliate.partners` registry. No partner is activated by default; add a partner only after reviewing the brand's affiliate terms, supported route, search URL format, and tracking permissions.

Travelpayouts link conversion uses the server-side partner-links API. Configure these values through environment variables or a secret manager:

| Variable | Purpose |
|---|---|
| `TRAVELPAYOUTS_API_TOKEN` | API token; never expose it to React |
| `TRAVELPAYOUTS_TRS` | Project / traffic-source ID subscribed to the brand |
| `TRAVELPAYOUTS_MARKER` | Travelpayouts partner marker |
| `TRAVELPAYOUTS_API_BASE_URL` | Defaults to `https://api.travelpayouts.com` |
| `AFFILIATE_CLICK_TTL` | Click-token lifetime; defaults to `5m` |

The link API requires the project to be connected to the brand program. It permits up to 100 requests per minute per marker and no more than 10 links per request. FlyScanner currently creates one link after a user click and falls back to the approved brand search URL if conversion fails. Do not add the Travelpayouts flight Search API alongside Sabre unless the applicable program terms explicitly permit that combination.

Current affiliate endpoints:
- `GET /api/v1/offers/{offerToken}/partners`
- `POST /api/v1/affiliate-clicks` with `offerToken` and `partnerCode` only
- `GET /api/v1/affiliate-redirects/{clickToken}` — single-use, short-lived HTTP 302

No public-web crawler is enabled in this branch. "Permitted discovery" currently means manually reviewing public pages and adding only approved destinations to the registry. A crawler requires its own allowlist, robots.txt and terms review, crawl-rate limits, source provenance, and HTML/sitemap parsing tests before it can be safely enabled.
