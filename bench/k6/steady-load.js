// E1 (accuracy), E3 (Redis failure) and E5 (Kafka failure).
// Sends a fixed request rate for one client, whatever the server does (open model).
// Faults for E3/E5 are injected by bench/scripts/run.sh while this runs.
//
// k6 run -e RATE=50 -e DURATION=3m -e QUOTA=100 -e WINDOW=10 bench/k6/steady-load.js
import { createClient, checkLimit } from './lib.js';

const RATE = Number(__ENV.RATE || 50);
const DURATION = __ENV.DURATION || '3m';
const QUOTA = Number(__ENV.QUOTA || 100);
const WINDOW = Number(__ENV.WINDOW || 10);
const STRICT = __ENV.STRICT !== '0'; // E3/E5 set STRICT=0: errors are expected there

export const options = {
  scenarios: {
    load: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: 50,
      maxVUs: Number(__ENV.MAX_VUS || 600),
    },
  },
  // A run is only valid if k6 actually sent the planned load.
  thresholds: STRICT
    ? { dropped_iterations: ['count==0'], errors: ['count==0'] }
    : {},
};

export function setup() {
  return { clientId: createClient(QUOTA, WINDOW) };
}

export default function (data) {
  checkLimit(data.clientId);
}
