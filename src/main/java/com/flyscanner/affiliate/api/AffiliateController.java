package com.flyscanner.affiliate.api;

import com.flyscanner.affiliate.application.AffiliateService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class AffiliateController {
    private final AffiliateService service;
    public AffiliateController(AffiliateService service) { this.service = service; }

    @GetMapping("/offers/{offerToken}/partners")
    public List<PartnerOptionResponse> partners(@PathVariable String offerToken) {
        return service.listPartners(offerToken);
    }

    @PostMapping("/affiliate-clicks")
    public AffiliateClickResponse createClick(@Valid @RequestBody CreateAffiliateClickRequest request) {
        return service.createClick(request.offerToken(), request.partnerCode());
    }

    @GetMapping("/affiliate-redirects/{clickToken}")
    public ResponseEntity<Void> redirect(@PathVariable String clickToken) {
        URI destination = service.consumeRedirect(clickToken);
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(destination);
        headers.setCacheControl(CacheControl.noStore());
        headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
        headers.set("X-Content-Type-Options", "nosniff");
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> badRequest(IllegalArgumentException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("NOT_FOUND", exception.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> conflict(IllegalStateException exception) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(new ApiError("EXPIRED_OR_UNAVAILABLE", exception.getMessage()));
    }

    public record ApiError(String code, String message) {}
}
