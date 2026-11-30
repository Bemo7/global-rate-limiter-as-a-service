// Shared helpers for the rate-limiter benchmark.
// Matches the API in rate-limiter-service:
//   POST /clients            {name, quota, windowSeconds}  -> 200 {id, ...}
//   POST /rate-limit/check   {clientId}                    -> 200 allowed | 429 rejected
import http from 'k6/http';
import { Counter } from 'k6/metrics';

// Through nginx by default. The bench nginx config strips the /rate-limiter prefix.
export const BASE_URL = __ENV.BASE_URL || 'http://localhost/rate-limiter';
const HEADERS = { 'Content-Type': 'application/json' };
// Client-side timeout. Redis outages can make requests hang for up to the Redis
// client timeout (Lettuce defaults to 60 s), so cap it and count timeouts as errors.
const TIMEOUT = __ENV.TIMEOUT || '10s';

// 429 is a correct answer from a rate limiter, so it is not a failed request.
http.setResponseCallback(http.expectedStatuses(200, 429));

export const admitted = new Counter('admitted');
export const rejected = new Counter('rejected');
export const errors = new Counter('errors');

// Every run creates a fresh client, so runs never share Redis keys or local caches.
export function createClient(quota, windowSeconds) {
  const res = http.post(
    `${BASE_URL}/clients`,
    JSON.stringify({ name: `bench-${Date.now()}`, quota, windowSeconds }),
    { headers: HEADERS, tags: { name: 'create-client' } },
  );
  if (res.status !== 200) {
    throw new Error(`Could not create a client (HTTP ${res.status}): ${res.body}`);
  }
  return res.json('id');
}

export function checkLimit(clientId) {
  const res = http.post(
    `${BASE_URL}/rate-limit/check`,
    JSON.stringify({ clientId }),
    { headers: HEADERS, timeout: TIMEOUT, tags: { name: 'check' } },
  );
  if (res.status === 200) admitted.add(1);
  else if (res.status === 429) rejected.add(1);
  else errors.add(1); // includes timeouts (status 0) and 5xx
  return res;
}
