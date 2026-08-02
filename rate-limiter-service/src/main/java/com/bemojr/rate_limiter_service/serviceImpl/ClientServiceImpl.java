package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.rate_limiter_service.dto.CreateClientRequest;
import com.bemojr.rate_limiter_service.dto.CreateClientResponse;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.service.ClientService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Service layer for creating and storing client configuration records used by the rate limiter.
 */
@Service
@RequiredArgsConstructor
public class ClientServiceImpl implements ClientService {
    private final ClientRepository clientRepository;

    /**
     * Persists a new client definition and returns the created record as a response DTO.
     */
    public CreateClientResponse create(CreateClientRequest request) {
        Client client = Client.builder()
                .name(request.getName())
                .quota(request.getQuota())
                .windowSeconds(request.getWindowSeconds())
                .active(true)
                .build();

        clientRepository.save(client);

        return CreateClientResponse.builder()
                .id(client.getId())
                .name(client.getName())
                .quota(client.getQuota())
                .windowSeconds(client.getWindowSeconds())
                .build();
    }

}