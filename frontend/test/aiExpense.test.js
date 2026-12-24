import test from "node:test";
import assert from "node:assert/strict";
import axiosInstance from "../src/api/axiosInstance.js";
import { draftError, extractExpense } from "../src/api/aiExpenseApi.js";

const draft = { description: "tea", amount: 20.5, expenseDate: null,
  category: "Food", requiresConfirmation: true, clarifications: ["Which date?"] };

test("only the sentence is sent, with JWT and timeout, never a save", async t => {
  globalThis.localStorage = { getItem: () => "mock-jwt" };
  let calls = 0;
  mockAdapter(t, async config => {
    calls++;
    assert.equal(config.url, "/expenses/ai/extract");
    assert.equal(config.method, "post");
    assert.equal(config.headers.Authorization, "Bearer mock-jwt");
    assert.equal(config.timeout, 12000);
    assert.deepEqual(JSON.parse(config.data), { text: "tea 20.50" });
    return { data: draft };
  });
  assert.deepEqual(await extractExpense(" tea 20.50 "), draft);
  assert.equal(calls, 1);
});

test("reject malformed drafts and confirmation bypass", async t => {
  globalThis.localStorage = { getItem: () => "mock-jwt" };
  mockAdapter(t, async () => ({ data: { ...draft, requiresConfirmation: false } }));
  await assert.rejects(extractExpense("tea 20"), /Invalid draft/);
});

test("safe manual fallback messages", () => {
  for (const [status, message] of [[429, /limit/], [503, /unavailable/], [504, /timed out/], [502, /read/]]) {
    const safe = draftError({ response: { status, data: "private" } });
    assert.match(safe, message);
    assert.doesNotMatch(safe, /private/);
  }
});

function mockAdapter(t, adapter) {
  const original = axiosInstance.defaults.adapter;
  axiosInstance.defaults.adapter = adapter;
  t.after(() => {
    axiosInstance.defaults.adapter = original;
    delete globalThis.localStorage;
  });
}
