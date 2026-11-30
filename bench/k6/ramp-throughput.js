// E2: throughput and latency ceiling.
// Steps the offered load through LEVELS, each held for 50 s after a 10 s ramp.
// QUOTA is huge by default so every request is admitted and takes the full path
// (Redis + Kafka publish). Run again with QUOTA=1 to measure the rejection path.
//
// k6 run -e QUOTA=1000000000 -e WINDOW=60 bench/k6/ramp-throughput.js
import { createClient, checkLimit } from './lib.js';

// Keep in sync with E2_LEVELS in bench/analysis/analyze.py.
const LEVELS = [100, 250, 500, 1000, 1500, 2000];
const QUOTA = Number(__ENV.QUOTA || 1000000000);
const WINDOW = Number(__ENV.WINDOW || 60);

const stages = [];
for (const level of LEVELS) {
  stages.push({ target: level, duration: '10s' }); // ramp
  stages.push({ target: level, duration: '50s' }); // hold (measured)
}

export const options = {
  scenarios: {
    ramp: {
      executor: 'ramping-arrival-rate',
      startRate: LEVELS[0],
      timeUnit: '1s',
      stages,
      preAllocatedVUs: 200,
      maxVUs: Number(__ENV.MAX_VUS || 3000),
    },
  },
  // No thresholds: dropped iterations and errors at high load are the result.
};

export function setup() {
  return { clientId: createClient(QUOTA, WINDOW) };
}

export default function (data) {
  checkLimit(data.clientId);
}
