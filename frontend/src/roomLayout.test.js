import test from "node:test";
import assert from "node:assert/strict";
import { effectiveCapacity, effectiveLayout, effectivePositions } from "./roomLayout.js";

const room = (mode, positions) => ({
  mode,
  layoutJson: JSON.stringify({
    columns: [{ benches: Array.from({ length: 4 }, () => ({ positions, singlePositions: positions, blocked: [] })) }],
  }),
});

test("default two-seat benches use three seats only for mixed semester mode", () => {
  const value = room("DEFAULT", 2);
  assert.equal(effectivePositions(value, { positions: 2 }, false), 2);
  assert.equal(effectivePositions(value, { positions: 2 }, true), 3);
  assert.equal(effectiveCapacity(value, false), 8);
  assert.equal(effectiveCapacity(value, true), 12);
  assert.deepEqual(effectiveLayout(value, true).columns[0].benches.map((bench) => bench.positions), [3, 3, 3, 3]);
});

test("special two-seat benches stay at two seats in both modes", () => {
  const value = room("SPECIAL", 2);
  assert.equal(effectivePositions(value, { positions: 2 }, false), 2);
  assert.equal(effectivePositions(value, { positions: 2 }, true), 2);
  assert.equal(effectiveCapacity(value, false), 8);
  assert.equal(effectiveCapacity(value, true), 8);
});

test("three-seat benches retain three positions, with special single-seat profiles preserved", () => {
  const defaultRoom = room("DEFAULT", 3);
  const specialRoom = { ...room("SPECIAL", 3), layoutJson: JSON.stringify({
    columns: [{ benches: [{ positions: 3, singlePositions: 3, blocked: [] }] }],
  }) };
  assert.equal(effectivePositions(defaultRoom, { positions: 3 }, false), 3);
  assert.equal(effectivePositions(defaultRoom, { positions: 3 }, true), 3);
  assert.equal(effectivePositions(specialRoom, { positions: 3, singlePositions: 3 }, false), 3);
  assert.equal(effectivePositions(specialRoom, { positions: 3, singlePositions: 3 }, true), 3);
});
