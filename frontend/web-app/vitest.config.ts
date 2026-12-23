import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    // Each worker loads its own jsdom and Angular: more of them cost memory and save no time.
    maxWorkers: 2,
  },
});
