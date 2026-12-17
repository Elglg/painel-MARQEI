import { test } from "node:test";
import assert from "node:assert/strict";
import handlerModule from "./auto-confirm.js";

const {
  createAutoConfirmHandler,
  loadServiceAccountFromEnv,
  isRateLimited,
} = handlerModule;

function createInMemoryFirestore(seed = {}) {
  const store = new Map();
  for (const [path, data] of Object.entries(seed)) {
    store.set(path, structuredClone(data));
  }

  function makeDocRef(path) {
    const parts = path.split("/");
    const id = parts[parts.length - 1];
    return {
      path,
      id,
      collection(subName) {
        return makeCollectionRef(`${path}/${subName}`);
      },
    };
  }

  function makeQueryRef(prefix, filters = []) {
    return {
      prefix,
      filters,
      where(field, op, value) {
        return makeQueryRef(prefix, [...filters, { field, op, value }]);
      },
      doc(docId) {
        return makeDocRef(`${prefix}/${docId}`);
      },
      collection(subName) {
        return makeQueryRef(`${prefix}/${subName}`);
      },
    };
  }

  function makeCollectionRef(prefix) {
    return makeQueryRef(prefix, []);
  }

  function readQuery(ref) {
    if (ref.path) {
      const val = store.get(ref.path);
      return {
        exists: val !== undefined,
        id: ref.id,
        data: () => (val !== undefined ? structuredClone(val) : undefined),
      };
    }
    const docs = [];
    const expectedSlashCount = ref.prefix.split("/").length + 1;
    for (const [docPath, data] of store.entries()) {
      if (!docPath.startsWith(`${ref.prefix}/`)) continue;
      if (docPath.split("/").length !== expectedSlashCount) continue;
      let match = true;
      for (const f of ref.filters) {
        if (f.op === "==" && data?.[f.field] !== f.value) {
          match = false;
          break;
        }
      }
      if (match) {
        const docId = docPath.split("/").pop();
        docs.push({
          id: docId,
          exists: true,
          data: () => structuredClone(data),
        });
      }
    }
    return { docs, empty: docs.length === 0 };
  }

  return {
    store,
    collection(name) {
      return makeCollectionRef(name);
    },
    async runTransaction(fn) {
      const staged = new Map(store);
      const tx = {
        async get(ref) {
          return readQuery(ref);
        },
        set(ref, data) {
          staged.set(ref.path, structuredClone(data));
        },
        update(ref, patch) {
          const prev = staged.get(ref.path) || {};
          staged.set(ref.path, { ...prev, ...structuredClone(patch) });
        },
      };
      const result = await fn(tx);
      store.clear();
      for (const [k, v] of staged.entries()) {
        store.set(k, v);
      }
      return result;
    },
  };
}

function createMockRes() {
  const headers = {};
  return {
    statusCode: 200,
    headers,
    body: null,
    setHeader(k, v) {
      headers[k.toLowerCase()] = v;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.body = payload;
      return this;
    },
  };
}

test("loadServiceAccountFromEnv supports raw JSON, base64 JSON, and separate vars", () => {
  const raw = JSON.stringify({
    project_id: "proj-1",
    client_email: "svc@proj-1.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\\nabc\\n-----END PRIVATE KEY-----\\n",
  });
  const parsedRaw = loadServiceAccountFromEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: raw });
  assert.equal(parsedRaw.client_email, "svc@proj-1.iam.gserviceaccount.com");
  assert.ok(parsedRaw.private_key.includes("\nabc\n"));

  const b64 = Buffer.from(raw, "utf8").toString("base64");
  const parsedB64 = loadServiceAccountFromEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: b64 });
  assert.equal(parsedB64.project_id, "proj-1");

  const parsedSplit = loadServiceAccountFromEnv({
    FIREBASE_PROJECT_ID: "proj-2",
    FIREBASE_CLIENT_EMAIL: "bot@proj-2.iam.gserviceaccount.com",
    FIREBASE_PRIVATE_KEY: "line1\\nline2",
  });
  assert.equal(parsedSplit.private_key, "line1\nline2");
  assert.equal(loadServiceAccountFromEnv({}), null);
});

test("auto-confirm handler validates method, parameters, and missing server config", async () => {
  const handler = createAutoConfirmHandler({
    getFirebaseContext: () => null,
  });

  const resGet = createMockRes();
  await handler({ method: "GET", headers: {}, body: {} }, resGet);
  assert.equal(resGet.statusCode, 405);

  const resBadSlug = createMockRes();
  await handler({ method: "POST", headers: {}, body: { slug: "../evil", requestId: "req123456" } }, resBadSlug);
  assert.equal(resBadSlug.statusCode, 400);

  const resNoConfig = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req12345678" } },
    resNoConfig
  );
  assert.equal(resNoConfig.statusCode, 503);
  assert.equal(resNoConfig.body.status, "server_not_configured");
});

test("auto-confirm handler confirms booking in Firestore transaction and rejects conflicts with 409", async () => {
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true },
    "users/owner_1/services/srv_1": { id: "srv_1", name: "Corte", price: 70, durationMinutes: 45 },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      busySlots: [],
    },
    "public_booking/studio-a/requests/req_valid_1": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Fernanda",
      clientPhone: "11999998888",
      serviceId: "srv_1",
      serviceName: "Corte",
      servicePrice: 70,
      durationMinutes: 45,
      date: "2026-12-23",
      time: "10:00",
      status: "pendente",
    },
    "public_booking/studio-a/requests/req_conflict_2": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Paula",
      clientPhone: "11988887777",
      serviceId: "srv_1",
      serviceName: "Corte",
      servicePrice: 70,
      durationMinutes: 45,
      date: "2026-12-23",
      time: "10:15",
      status: "pendente",
    },
  });

  const handler = createAutoConfirmHandler({
    getFirebaseContext: () => ({
      db,
      auth: null,
      serverTimestamp: () => "TS",
    }),
    nowProvider: () => 1_700_000_000_000,
    rateLimiter: () => false,
  });

  const resOk = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req_valid_1" } },
    resOk
  );
  assert.equal(resOk.statusCode, 200);
  assert.equal(resOk.body.ok, true);
  assert.equal(resOk.body.status, "confirmed");
  assert.equal(resOk.body.appointmentId, "auto_req_valid_1");
  assert.equal(db.store.get("users/owner_1/appointments/auto_req_valid_1").status, "agendado");

  // Second request overlapping 10:00-10:45 gets 409 conflict!
  const resConflict = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req_conflict_2" } },
    resConflict
  );
  assert.equal(resConflict.statusCode, 409);
  assert.equal(resConflict.body.ok, false);
  assert.equal(resConflict.body.status, "rejected_conflict");
  assert.equal(db.store.get("public_booking/studio-a/requests/req_conflict_2").status, "recusado");
});

test("rate limiter blocks bursts above threshold within window", () => {
  const bucket = new Map();
  const base = 1_700_000_000_000;
  for (let i = 0; i < 20; i++) {
    assert.equal(isRateLimited("1.2.3.4", base + i, bucket), false);
  }
  assert.equal(isRateLimited("1.2.3.4", base + 500, bucket), true);
  assert.equal(isRateLimited("1.2.3.4", base + 61_000, bucket), false);
});

test("auto-confirm handler confirms standalone product_order and returns 409 rejected_stock when out of stock", async () => {
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true },
    "users/owner_1/products/prod_1": { id: "prod_1", name: "Balm Labial", price: 28, qty: 2, forSale: true },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      busySlots: [],
      products: [{ id: "prod_1", name: "Balm Labial", price: 28, qty: 2 }],
    },
    "public_booking/studio-a/requests/req_order_ok": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "product_order",
      clientName: "Patrícia",
      clientPhone: "11977771111",
      products: [{ productId: "prod_1", name: "Balm Labial", unitPrice: 28, qty: 2 }],
      productsTotal: 56,
      date: "",
      time: "",
      status: "pendente",
    },
    "public_booking/studio-a/requests/req_order_empty_stock": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "product_order",
      clientName: "Camila",
      clientPhone: "11966662222",
      products: [{ productId: "prod_1", name: "Balm Labial", unitPrice: 28, qty: 1 }],
      productsTotal: 28,
      date: "",
      time: "",
      status: "pendente",
    },
  });

  const handler = createAutoConfirmHandler({
    getFirebaseContext: () => ({
      db,
      auth: null,
      serverTimestamp: () => "TS",
    }),
    nowProvider: () => 1_700_000_000_000,
    rateLimiter: () => false,
  });

  const resOrderOk = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req_order_ok" } },
    resOrderOk
  );
  assert.equal(resOrderOk.statusCode, 200);
  assert.equal(resOrderOk.body.ok, true);
  assert.equal(resOrderOk.body.status, "confirmed");
  assert.equal(resOrderOk.body.requestType, "product_order");
  assert.equal(resOrderOk.body.transactionId, "order_req_order_ok");

  // Stock is now 0, so second request returns 409 rejected_stock
  const resStockOut = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req_order_empty_stock" } },
    resStockOut
  );
  assert.equal(resStockOut.statusCode, 409);
  assert.equal(resStockOut.body.ok, false);
  assert.equal(resStockOut.body.status, "rejected_stock");
});

test("auto-confirm handler returns 200 awaiting_pix when advance deposit is required and unpaid", async () => {
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true, pixEnabled: true, pixMode: "mercadopago" },
    "users/owner_1/services/srv_1": {
      id: "srv_1",
      name: "Mechas",
      price: 300,
      advanceEnabled: true,
      advanceType: "fixed",
      advanceValue: 50,
      durationMinutes: 120,
    },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      pixEnabled: true,
      busySlots: [],
    },
    "public_booking/studio-a/requests/req_pix_wait": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "service_booking",
      clientName: "Larissa",
      clientPhone: "11999990000",
      serviceId: "srv_1",
      serviceName: "Mechas",
      servicePrice: 300,
      durationMinutes: 120,
      advanceAmount: 50,
      pixStatus: "awaiting_payment",
      date: "2026-12-29",
      time: "09:00",
      status: "pendente",
    },
  });

  const handler = createAutoConfirmHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    nowProvider: () => 1_700_000_000_000,
    rateLimiter: () => false,
  });

  const resWait = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { slug: "studio-a", requestId: "req_pix_wait" } },
    resWait
  );
  assert.equal(resWait.statusCode, 200);
  assert.equal(resWait.body.ok, true);
  assert.equal(resWait.body.status, "awaiting_pix");
  assert.equal(resWait.body.expectedAdvanceAmount, 50);
  assert.equal(db.store.get("users/owner_1/appointments/auto_req_pix_wait"), undefined);
});


