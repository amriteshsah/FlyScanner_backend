package com.flyscanner.sabre;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flyscanner.search.supplier.SupplierSearchException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/** Converts Sabre HTTP failures into safe, actionable provider-status messages. */
final class SabreProviderErrors {
    private static final ObjectMapper JSON = new ObjectMapper();

    private SabreProviderErrors() {
    }

    static SupplierSearchException oauthFailure(RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        String message = switch (status) {
            case 400, 401 -> "Sabre OAuth authentication failed (HTTP " + status
                    + "). Verify the sandbox EPR username, group, domain, password and OAuth v2 credentials.";
            case 403 -> "Sabre OAuth authorization failed (HTTP 403). Verify PCC/EPR permissions; "
                    + "if Sabre provisioned an application Client ID and Client Secret, check whether OAuth v3 is required.";
            case 404 -> "Sabre OAuth endpoint was not found (HTTP 404). Check the certification token URL.";
            case 429 -> "Sabre OAuth rate limit reached (HTTP 429). Retry with provider-approved backoff.";
            default -> status >= 500
                    ? "Sabre OAuth service is temporarily unavailable (HTTP " + status + ")."
                    : "Sabre OAuth request failed (HTTP " + status + ").";
        };
        return new SupplierSearchException(message);
    }

    static SupplierSearchException searchFailure(RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        String detail = extractSearchError(exception.getResponseBodyAsString());
        String message = switch (status) {
            case 400 -> "Sabre rejected the Flight Shop Lite search request (HTTP 400)."
                    + (detail.isBlank() ? " Check the mapped journeys, travelers, fare and processingOptions."
                    : " " + detail);
            case 401 -> "Sabre rejected the access token (HTTP 401). Check token environment, expiry and Authorization header.";
            case 403 -> "Sabre denied Flight Shop Lite access (HTTP 403). Check API entitlement, PCC and EPR permissions.";
            case 404 -> "Sabre Flight Shop Lite endpoint was not found (HTTP 404). Verify the certification endpoint and API version.";
            case 429 -> "Sabre search rate limit reached (HTTP 429). Retry with provider-approved backoff.";
            default -> status >= 500
                    ? "Sabre Flight Shop Lite is temporarily unavailable (HTTP " + status + ")."
                    : "Sabre Flight Shop Lite request failed (HTTP " + status + ").";
        };
        return new SupplierSearchException(message);
    }

    static SupplierSearchException connectivityFailure(ResourceAccessException exception) {
        return new SupplierSearchException(
                "FlyScanner could not connect to Sabre. Check Codespaces internet access, DNS, TLS and provider availability.");
    }

    static SupplierSearchException emptyResponse() {
        return new SupplierSearchException("Sabre Flight Shop Lite returned an empty response.");
    }

    static SupplierSearchException responseContainsErrors(String detail) {
        String safeDetail = safeDetail(detail);
        return new SupplierSearchException("Sabre returned an error in its Flight Shop Lite response."
                + (safeDetail.isBlank() ? "" : " " + safeDetail));
    }

    private static String extractSearchError(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonNode errors = JSON.readTree(body).path("errors");
            if (!errors.isArray() || errors.isEmpty()) return "";
            JsonNode error = errors.get(0);
            String type = safeDetail(text(error, "type"));
            String description = safeDetail(text(error, "description"));
            String fieldPath = safeDetail(text(error, "fieldPath"));
            String fieldName = safeDetail(text(error, "fieldName"));
            StringBuilder detail = new StringBuilder();
            if (!type.isBlank()) detail.append("Error: ").append(type).append(".");
            if (!description.isBlank()) detail.append(" ").append(description);
            String field = !fieldPath.isBlank() ? fieldPath : fieldName;
            if (!field.isBlank()) detail.append(" Field: ").append(field).append(".");
            return detail.toString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() ? value.asText() : "";
    }

    private static String safeDetail(String value) {
        if (value == null || value.isBlank()) return "";
        String normalized = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        if (normalized.length() > 180) normalized = normalized.substring(0, 180);
        if (normalized.matches("(?i).*\\b(password|secret|token|authorization|clientsecret)\\b.*")) return "";
        return normalized;
    }
}
