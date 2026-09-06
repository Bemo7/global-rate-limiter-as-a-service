package com.bemojr.rate_limiter_service.controller;

import com.bemojr.rate_limiter_service.dto.RateLimitRequest;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.service.RateLimitService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.common.requests.ResponseHeader;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * REST endpoint for evaluating whether a client request is allowed under the configured quota.
 * It returns 200 when the client is within limits and 429 when the request should be rejected.
 */
@RestController
@RequestMapping("/rate-limit")
@RequiredArgsConstructor
public class RateLimitController {
    private final RateLimitService service;

    /**
     * Validates a client request against the active rate-limiting policy and returns the decision payload.
     */
    @PostMapping(value = "/check")
    public ResponseEntity<RateLimitResponse> check(@RequestBody @Valid RateLimitRequest request){
        RateLimitResponse rateLimitResponse = service.check(request.getClientId());
        HttpHeaders headers = new HttpHeaders();

        if (rateLimitResponse.isAllowed()) {
            headers.add("X-RateLimit-Limit", String.valueOf(rateLimitResponse.getMax()));
            headers.add("X-RateLimit-Remaining", String.valueOf(rateLimitResponse.getRemaining()));
            return new ResponseEntity<>(rateLimitResponse, headers, HttpStatus.OK);
        }
        else {
            headers.add("X-RateLimit-Limit", String.valueOf(rateLimitResponse.getMax()));
            headers.add("X-RateLimit-Remaining", String.valueOf(rateLimitResponse.getRemaining()));
            headers.add("Retry-After", "42");
            return new ResponseEntity<>(rateLimitResponse, headers, HttpStatus.TOO_MANY_REQUESTS);
        }
    }
}