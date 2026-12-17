import { test } from "node:test";
import assert from "node:assert/strict";
import pixPaymentModule from "./pix-payment.js";

const { createPixPaymentHandler } = pixPaymentModule;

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
      async get() {
        const val = store.get(path);
        return {
          exists: val !== undefined,
          id,
          data: () => (val !== undefined ? structuredClone(val) : undefined),
        };
      },
      async update(patch) {
        const prev = store.get(path) || {};
        store.set(path, { ...prev, ...structuredClone(patch) });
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
      async get() {
        return readQuery(this);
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

function seedBasePixData({ autoConfirm = true, token = "APP_USR-secret-token" } = {}) {
  const data = {
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": {
      autoConfirmOnlineBooking: autoConfirm,
      onlineBookingEnabled: true,
      pixEnabled: true,
      pixMode: "mercadopago",
      businessName: "Studio Glow",
    },
    "users/owner_1/services/srv_1": {
      id: "srv_1",
      name: "Escova",
      price: 100,
      promoEnabled: true,
      promoPrice: 80,
      advanceEnabled: true,
      advanceType: "percent",
      advanceValue: 50,
      durationMinutes: 60,
    },
    "public_booking/studio-glow": {
      slug: "studio-glow",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: autoConfirm,
      pixEnabled: true,
      pixMode: "mercadopago",
      businessName: "Studio Glow",
      busySlots: [],
    },
    "public_booking/studio-glow/requests/req_mp_1": {
      slug: "studio-glow",
      ownerUid: "owner_1",
      requestType: "service_booking",
      clientName: "Mariana Silva",
      clientPhone: "11999998888",
      serviceId: "srv_1",
      serviceName: "Escova",
      servicePrice: 80,
      durationMinutes: 60,
      advanceAmount: 40,
      pixMode: "mercadopago",
      pixStatus: "awaiting_payment",
      date: "2026-12-30",
      time: "15:00",
      status: "pendente",
    },
  };
  if (token) {
    data["users/owner_1/integrations/mercadopago"] = { accessToken: token };
  }
  return data;
}

test("pix-payment create generates PIX QR via Mercado Pago, caches it, and handles missing/invalid token", async () => {
  // Missing token -> 400 mercadopago_not_configured
  const dbNoToken = createInMemoryFirestore(seedBasePixData({ token: "" }));
  const handlerNoToken = createPixPaymentHandler({
    getFirebaseContext: () => ({ db: dbNoToken, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
  });
  const resNoToken = createMockRes();
  await handlerNoToken(
    { method: "POST", headers: {}, body: { action: "create", slug: "studio-glow", requestId: "req_mp_1" } },
    resNoToken
  );
  assert.equal(resNoToken.statusCode, 400);
  assert.equal(resNoToken.body.status, "mercadopago_not_configured");

  // Valid token -> calls MP POST /v1/payments with authoritative expectedAdvanceAmount = 40 (50% of promo 80)
  const db = createInMemoryFirestore(seedBasePixData());
  let fetchCalls = 0;
  let capturedPayload = null;
  const handler = createPixPaymentHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
    fetchImpl: async (url, init) => {
      fetchCalls += 1;
      capturedPayload = JSON.parse(init.body);
      assert.equal(url, "https://api.mercadopago.com/v1/payments");
      assert.equal(init.headers.Authorization, "Bearer APP_USR-secret-token");
      return {
        ok: true,
        status: 201,
        json: async () => ({
          id: "987654321",
          point_of_interaction: {
            transaction_data: {
              qr_code: "000201PIXCODE",
              qr_code_base64: "iVBORw0KGgo=",
              ticket_url: "https://mp.com/ticket",
            },
          },
        }),
      };
    },
  });

  const resCreate = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { host: "marqeiagendamento.vercel.app" },
      body: { action: "create", slug: "studio-glow", requestId: "req_mp_1" },
    },
    resCreate
  );
  assert.equal(resCreate.statusCode, 200);
  assert.equal(resCreate.body.ok, true);
  assert.equal(resCreate.body.mpPaymentId, "987654321");
  assert.equal(resCreate.body.qrCode, "000201PIXCODE");
  assert.equal(resCreate.body.amount, 40);
  assert.equal(capturedPayload.transaction_amount, 40);
  assert.equal(capturedPayload.external_reference, "studio-glow:req_mp_1");
  assert.match(capturedPayload.notification_url, /action=webhook/);

  // Second create reuses cached mpQrCode without extra MP API call
  const resCached = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { action: "create", slug: "studio-glow", requestId: "req_mp_1" } },
    resCached
  );
  assert.equal(resCached.statusCode, 200);
  assert.equal(resCached.body.qrCode, "000201PIXCODE");
  assert.equal(fetchCalls, 1);
});

test("pix-payment status & webhook verify payment amount/reference and settle booking", async () => {
  const db = createInMemoryFirestore(seedBasePixData({ autoConfirm: true }));
  db.store.set("public_booking/studio-glow/requests/req_mp_1", {
    ...db.store.get("public_booking/studio-glow/requests/req_mp_1"),
    mpPaymentId: "pay_777",
    mpQrCode: "000201PIXCODE",
  });

  // Spoofed external_reference rejected
  const spoofHandler = createPixPaymentHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
    fetchImpl: async () => ({
      ok: true,
      status: 200,
      json: async () => ({
        id: "pay_777",
        status: "approved",
        external_reference: "other-salon:other-req",
        transaction_amount: 40,
      }),
    }),
  });
  const resSpoof = createMockRes();
  await spoofHandler(
    {
      method: "POST",
      headers: {},
      query: { action: "webhook", slug: "studio-glow", requestId: "req_mp_1" },
      body: { data: { id: "pay_777" } },
    },
    resSpoof
  );
  assert.equal(resSpoof.statusCode, 400);
  assert.equal(resSpoof.body.status, "reference_mismatch");

  // Underpayment rejected
  const underpayHandler = createPixPaymentHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
    fetchImpl: async () => ({
      ok: true,
      status: 200,
      json: async () => ({
        id: "pay_777",
        status: "approved",
        external_reference: "studio-glow:req_mp_1",
        transaction_amount: 10,
      }),
    }),
  });
  const resUnder = createMockRes();
  await underpayHandler(
    { method: "POST", headers: {}, body: { action: "status", slug: "studio-glow", requestId: "req_mp_1" } },
    resUnder
  );
  assert.equal(resUnder.statusCode, 400);
  assert.equal(resUnder.body.status, "amount_mismatch");

  // Valid approved payment auto-confirms appointment + records Financial transaction
  const okHandler = createPixPaymentHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
    nowProvider: () => 1_700_001_000_000,
    fetchImpl: async () => ({
      ok: true,
      status: 200,
      json: async () => ({
        id: "pay_777",
        status: "approved",
        external_reference: "studio-glow:req_mp_1",
        transaction_amount: 40,
      }),
    }),
  });
  const resOk = createMockRes();
  await okHandler(
    { method: "POST", headers: {}, body: { action: "status", slug: "studio-glow", requestId: "req_mp_1" } },
    resOk
  );
  assert.equal(resOk.statusCode, 200);
  assert.equal(resOk.body.ok, true);
  assert.equal(resOk.body.pixStatus, "paid");
  assert.equal(resOk.body.requestStatus, "aprovado");
  assert.equal(resOk.body.appointmentId, "auto_req_mp_1");
  assert.equal(db.store.get("users/owner_1/transactions/advpix_req_mp_1").value, 40);
});

test("pix-payment settles pixStatus=paid in manual confirmation mode without auto-creating appointment", async () => {
  const db = createInMemoryFirestore(seedBasePixData({ autoConfirm: false }));
  db.store.set("public_booking/studio-glow/requests/req_mp_1", {
    ...db.store.get("public_booking/studio-glow/requests/req_mp_1"),
    mpPaymentId: "pay_manual_1",
  });

  const handler = createPixPaymentHandler({
    getFirebaseContext: () => ({ db, auth: null, serverTimestamp: () => "TS" }),
    rateLimiter: () => false,
    nowProvider: () => 1_700_002_000_000,
    fetchImpl: async () => ({
      ok: true,
      status: 200,
      json: async () => ({
        id: "pay_manual_1",
        status: "approved",
        external_reference: "studio-glow:req_mp_1",
        transaction_amount: 40,
      }),
    }),
  });

  const res = createMockRes();
  await handler(
    { method: "POST", headers: {}, body: { action: "status", slug: "studio-glow", requestId: "req_mp_1" } },
    res
  );
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.pixStatus, "paid");
  assert.equal(res.body.requestStatus, "pendente");
  assert.equal(db.store.get("public_booking/studio-glow/requests/req_mp_1").pixStatus, "paid");
  assert.equal(db.store.get("users/owner_1/appointments/auto_req_mp_1"), undefined);
});
