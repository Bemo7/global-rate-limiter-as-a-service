package com.bemojr.rate_limiter_service.util;

import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class RedisKeyGenerator {
    public String rateLimitKey(UUID clientId){
        return "rate_limit:" + clientId;
    }

    public String clientConfigKey(UUID clientId) {
        return "client_config:" + clientId;
    }
}