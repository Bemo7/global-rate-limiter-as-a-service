package com.bemojr.rate_limiter_service.controller;

import com.bemojr.rate_limiter_service.dto.CreateClientRequest;
import com.bemojr.rate_limiter_service.dto.CreateClientResponse;
import com.bemojr.rate_limiter_service.dto.RateLimitRequest;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.service.ClientService;
import com.bemojr.rate_limiter_service.service.RateLimitService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller responsible for client registration operations.
 * New clients are created here before they can be evaluated by the rate limiter.
 */
@RestController
@RequestMapping("/clients")
@RequiredArgsConstructor
public class ClientController {
    private final ClientService service;

    /**
     * Creates a new client configuration and returns the stored client metadata.
     */
    @PostMapping
    public ResponseEntity<CreateClientResponse> create(@RequestBody @Valid CreateClientRequest request){
        return ResponseEntity.ok(service.create(request));
    }
}