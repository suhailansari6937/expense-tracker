import test from "node:test";
import assert from "node:assert/strict";
import api from "../src/api/axiosInstance.js";

test("only a 401 from the current session logs the user out", async (t) => {
  let token = "first";
  const redirects = [];
  globalThis.localStorage = {
    getItem: () => token,
    removeItem: () => { token = null; },
  };
  globalThis.window = { location: { replace: url => redirects.push(url) } };
  t.after(() => {
    delete globalThis.localStorage;
    delete globalThis.window;
  });

  async function rejectRequest(url, status, beforeResponse = () => {}) {
    await assert.rejects(api.request({
      url,
      adapter: async (config) => {
        beforeResponse();
        throw Object.assign(new Error("test response"), { config, response: { status } });
      },
    }), /test response/);
  }

  await rejectRequest("/auth/login", 401);
  await rejectRequest("/expenses", 403);
  await rejectRequest("/budget", 400);
  await rejectRequest("/expenses", 400);
  await rejectRequest("/budget/status", 404);
  assert.deepEqual(redirects, []);
  assert.equal(token, "first");
  await rejectRequest("/expenses", 401, () => { token = "second"; });
  assert.equal(token, "second");
  assert.deepEqual(redirects, []);
  await rejectRequest("/budget/status", 401);
  assert.equal(token, null);
  assert.deepEqual(redirects, ["/?expired=1"]);
});
