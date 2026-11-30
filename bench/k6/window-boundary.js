// E4: fixed-window boundary burst.
// The Lua script is a fixed window: INCR, and EXPIRE on the first request.
// So the window starts at the first request ("prime") and resets WINDOW seconds later.
// This sends QUOTA requests just before the reset and QUOTA just after.
// Expected with a fixed window: about 2 x QUOTA - 1 admitted within ~1.4 s.
//
// k6 run -e QUOTA=100 -e WINDOW=10 bench/k6/window-boundary.js
import { createClient, checkLimit } from './lib.js';

const QUOTA = Number(__ENV.QUOTA || 100);
const WINDOW = Number(__ENV.WINDOW || 10);

function burstScenario(startMs) {
  return {
    executor: 'constant-arrival-rate',
    exec: 'burst',
    rate: QUOTA * 2, // per second, for 500 ms = QUOTA requests
    timeUnit: '1s',
    duration: '500ms',
    preAllocatedVUs: QUOTA,
    maxVUs: QUOTA * 3,
    startTime: `${startMs}ms`,
  };
}

export const options = {
  scenarios: {
    prime: { executor: 'shared-iterations', exec: 'prime', vus: 1, iterations: 1, startTime: '0s' },
    before: burstScenario(WINDOW * 1000 - 700),
    after: burstScenario(WINDOW * 1000 + 200),
  },
};

export function setup() {
  return { clientId: createClient(QUOTA, WINDOW) };
}

export function prime(data) {
  checkLimit(data.clientId); // starts the Redis window
}

export function burst(data) {
  checkLimit(data.clientId);
}
