import assert from "node:assert/strict";
import test from "node:test";
import { demoTrainingTitle, deterministicUuid } from "./demo-seed.mjs";

test("deterministicUuid returns a stable, valid version 5 UUID", () => {
  const first = deterministicUuid("demo-wallet:test@example.test:2026-03-26");
  const second = deterministicUuid("demo-wallet:test@example.test:2026-03-26");

  assert.equal(first, second);
  assert.match(first, /^[0-9a-f]{8}-[0-9a-f]{4}-5[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
  assert.notEqual(first, deterministicUuid("demo-wallet:other@example.test:2026-03-26"));
});

test("demoTrainingTitle is stable for the current seed date", () => {
  assert.equal(demoTrainingTitle("2026-03-26"), "Assessment demo session 2026-03-26");
});
