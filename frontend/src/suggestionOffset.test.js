import test from "node:test";
import assert from "node:assert/strict";
import { createSuggestionOffsetStore, suggestionRequestBody } from "./suggestionOffset.js";

function memoryStorage() {
  const values = new Map();
  return {
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
  };
}

test("successive suggestions send the backend's next circular room offset", async () => {
  const storage = memoryStorage();
  const exam = { id: 41, studentsJson: JSON.stringify(["1BI24IS001", "1BI24IS002", "1BI24IS003"]) };
  const store = createSuggestionOffsetStore(storage);
  const sentBodies = [];

  const first = store.read(exam);
  sentBodies.push(suggestionRequestBody(first.value));
  const firstResponse = { nextOffset: 1 };
  store.write(first.key, firstResponse.nextOffset);

  const second = store.read({ ...exam, studentsJson: JSON.stringify([" 1bi24is003 ", "1bi24is001", "1bi24is002"]) });
  sentBodies.push(suggestionRequestBody(second.value));

  assert.deepEqual(sentBodies, ['{"shiftOffset":0}', '{"shiftOffset":1}']);
});

test("the next offset survives store recreation and resets for a different context", () => {
  const storage = memoryStorage();
  const exam = { id: 41, studentsJson: JSON.stringify(["1BI24IS001", "1BI24IS002"]) };
  const firstStore = createSuggestionOffsetStore(storage);
  const first = firstStore.read(exam);
  firstStore.write(first.key, 1);

  assert.equal(createSuggestionOffsetStore(storage).read(exam).value, 1);
  assert.equal(createSuggestionOffsetStore(storage).read({ ...exam, id: 42 }).value, 0);
  assert.equal(createSuggestionOffsetStore(storage).read({ ...exam, studentsJson: '["1BI24IS009"]' }).value, 0);
});

