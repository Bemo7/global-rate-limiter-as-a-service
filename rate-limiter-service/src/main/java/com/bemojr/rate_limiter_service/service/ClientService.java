package com.bemojr.rate_limiter_service.service;

import com.bemojr.rate_limiter_service.dto.CreateClientRequest;
import com.bemojr.rate_limiter_service.dto.CreateClientResponse;

public interface ClientService {
    CreateClientResponse create(CreateClientRequest request);
}
