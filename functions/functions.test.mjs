import { test } from "node:test";
import assert from "node:assert/strict";
import core from "./autoConfirmCore.js";
import processor from "./bookingProcessor.js";

const {
  normalizeBrazilDigits,
  hasActiveBusinessPlan,
  resolveRequestServices,
  resolveRequestProducts,
  hasScheduleConflict,
  pickClientMatch,
  appendBusySlot,
} = core;

const { processBookingRequestCreated } = processor;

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

test("normalizeBrazilDigits handles +55 prefix and punctuation", () => {
  assert.equal(normalizeBrazilDigits("+55 (11) 99999-8888"), "11999998888");
  assert.equal(normalizeBrazilDigits("11 99999-8888"), "11999998888");
  assert.equal(normalizeBrazilDigits("5511988887777"), "11988887777");
});

test("hasActiveBusinessPlan enforces active business, non-expired trial_business, or admin email", () => {
  const now = 1_700_000_000_000;
  assert.equal(hasActiveBusinessPlan({ status: "active", planType: "business_mensal", validUntil: 0 }, "", now), true);
  assert.equal(hasActiveBusinessPlan({ status: "active", planType: "mensal", validUntil: 0 }, "", now), false);
  assert.equal(hasActiveBusinessPlan({ status: "trial_business", planType: "trial", trialEndDate: now + 10000 }, "", now), true);
  assert.equal(hasActiveBusinessPlan({ status: "trial_business", planType: "trial", trialEndDate: now - 10 }, "", now), false);
  assert.equal(hasActiveBusinessPlan(null, "becca2julia@gmail.com", now), true);
});

test("processBookingRequestCreated skips when autoConfirmOnlineBooking is false", async () => {
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: false, onlineBookingEnabled: true },
    "public_booking/studio-a": { slug: "studio-a", ownerUid: "owner_1", enabled: true, autoConfirmOnlineBooking: false },
    "public_booking/studio-a/requests/req_1": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Ana",
      clientPhone: "11999998888",
      serviceId: "srv_1",
      serviceName: "Escova",
      servicePrice: 80,
      durationMinutes: 60,
      date: "2026-12-20",
      time: "10:00",
      status: "pendente",
    },
  });

  const res = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_1",
    nowMs: 1_700_000_000_000,
    serverTimestamp: "TS",
  });
  assert.equal(res.action, "skipped_manual_mode");
  assert.equal(db.store.get("public_booking/studio-a/requests/req_1").status, "pendente");
});

test("processBookingRequestCreated creates new client & appointment, approves request, and updates busySlots", async () => {
  const nowMs = 1_700_000_000_000;
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true, onlineBookingEnabled: true },
    "users/owner_1/services/srv_1": { id: "srv_1", name: "Corte + Escova", price: 120, durationMinutes: 60 },
    "users/owner_1/professionals/prof_1": { id: "prof_1", name: "Camila", active: true, commissionPercent: 45 },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      busySlots: [{ date: "2026-12-20", startTime: "08:00", durationMinutes: 30, professionalId: "" }],
    },
    "public_booking/studio-a/requests/req_2": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Carla Dias",
      clientPhone: "(11) 98888-1122",
      serviceId: "srv_1",
      serviceName: "Corte + Escova",
      servicePrice: 100,
      durationMinutes: 45,
      services: [{ serviceId: "srv_1", name: "Corte + Escova", price: 100, durationMinutes: 45 }],
      date: "2026-12-20",
      time: "14:00",
      notes: "Preferência por ponta reta",
      professionalId: "prof_1",
      professionalName: "Camila",
      status: "pendente",
    },
  });

  const res = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_2",
    nowMs,
    serverTimestamp: "TS",
  });

  assert.equal(res.action, "confirmed");
  assert.equal(res.appointmentId, "auto_req_2");
  assert.equal(res.clientId, "cli_auto_req_2");
  assert.equal(res.createdNewClient, true);

  const client = db.store.get("users/owner_1/clients/cli_auto_req_2");
  assert.equal(client.name, "Carla Dias");
  assert.equal(client.createdAt, nowMs);
  assert.equal(client.updatedAt, nowMs);

  const appt = db.store.get("users/owner_1/appointments/auto_req_2");
  assert.equal(appt.status, "agendado");
  assert.equal(appt.value, 120);
  assert.equal(appt.duration, 60);
  assert.equal(appt.professionalId, "prof_1");
  assert.equal(appt.commissionPercent, 45);
  assert.equal(appt.createdAt, nowMs);
  assert.equal(appt.updatedAt, nowMs);

  const req = db.store.get("public_booking/studio-a/requests/req_2");
  assert.equal(req.status, "aprovado");
  assert.equal(req.autoConfirmed, true);
  assert.equal(req.appointmentId, "auto_req_2");
  assert.equal(req.clientId, "cli_auto_req_2");

  const profile = db.store.get("public_booking/studio-a");
  assert.equal(profile.busySlots.length, 2);
  assert.equal(profile.busySlots[1].startTime, "14:00");
  assert.equal(profile.busySlots[1].durationMinutes, 60);
  assert.equal(profile.busySlots[1].professionalId, "prof_1");
});

test("processBookingRequestCreated reuses existing client by normalized +55 phone", async () => {
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true },
    "users/owner_1/clients/cli_existing": {
      id: "cli_existing",
      name: "Beatriz Souza",
      phone: "+55 11 97777-3344",
      archived: false,
    },
    "public_booking/studio-a": { slug: "studio-a", ownerUid: "owner_1", enabled: true, busySlots: [] },
    "public_booking/studio-a/requests/req_3": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Bia",
      clientPhone: "11977773344",
      serviceId: "srv_x",
      serviceName: "Manicure",
      servicePrice: 50,
      durationMinutes: 40,
      date: "2026-12-21",
      time: "11:00",
      status: "pendente",
    },
  });

  const res = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_3",
    nowMs: 1_700_000_000_000,
    serverTimestamp: "TS",
  });

  assert.equal(res.action, "confirmed");
  assert.equal(res.clientId, "cli_existing");
  assert.equal(res.createdNewClient, false);
  assert.equal(db.store.get("users/owner_1/clients/cli_auto_req_3"), undefined);
});

test("processBookingRequestCreated rejects on conflict with same professional or blocked time, but allows another professional", async () => {
  const baseSeed = {
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true },
    "users/owner_1/appointments/appt_exist": {
      id: "appt_exist",
      clientId: "c1",
      clientNameSnapshot: "Luiza",
      service: "Unhas",
      date: "2026-12-22",
      time: "15:00",
      duration: 60,
      status: "agendado",
      professionalId: "prof_1",
      professionalNameSnapshot: "Camila",
    },
    "users/owner_1/blocked_times/blk_1": {
      id: "blk_1",
      date: "2026-12-22",
      startTime: "12:00",
      endTime: "13:00",
      reason: "Almoço",
    },
    "public_booking/studio-a": { slug: "studio-a", ownerUid: "owner_1", enabled: true, busySlots: [] },
  };

  // Same professional at 15:30 -> overlaps 15:00-16:00 -> rejected
  const dbConflict = createInMemoryFirestore({
    ...baseSeed,
    "public_booking/studio-a/requests/req_c1": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Mariana",
      clientPhone: "11966665555",
      serviceId: "s1",
      serviceName: "Escova",
      servicePrice: 70,
      durationMinutes: 45,
      date: "2026-12-22",
      time: "15:30",
      professionalId: "prof_1",
      status: "pendente",
    },
  });
  const res1 = await processBookingRequestCreated({ db: dbConflict, slug: "studio-a", requestId: "req_c1", serverTimestamp: "TS" });
  assert.equal(res1.action, "rejected_conflict");
  assert.equal(dbConflict.store.get("public_booking/studio-a/requests/req_c1").status, "recusado");
  assert.equal(dbConflict.store.get("users/owner_1/appointments/auto_req_c1"), undefined);

  // Blocked time 12:30 -> rejected
  const dbBlock = createInMemoryFirestore({
    ...baseSeed,
    "public_booking/studio-a/requests/req_c2": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Mariana",
      clientPhone: "11966665555",
      serviceId: "s1",
      serviceName: "Escova",
      servicePrice: 70,
      durationMinutes: 30,
      date: "2026-12-22",
      time: "12:30",
      professionalId: "prof_2",
      status: "pendente",
    },
  });
  const res2 = await processBookingRequestCreated({ db: dbBlock, slug: "studio-a", requestId: "req_c2", serverTimestamp: "TS" });
  assert.equal(res2.action, "rejected_conflict");

  // Different professional prof_2 at 15:30 -> succeeds!
  const dbOtherProf = createInMemoryFirestore({
    ...baseSeed,
    "public_booking/studio-a/requests/req_ok": {
      slug: "studio-a",
      ownerUid: "owner_1",
      clientName: "Mariana",
      clientPhone: "11966665555",
      serviceId: "s1",
      serviceName: "Escova",
      servicePrice: 70,
      durationMinutes: 45,
      date: "2026-12-22",
      time: "15:30",
      professionalId: "prof_2",
      status: "pendente",
    },
  });
  const res3 = await processBookingRequestCreated({ db: dbOtherProf, slug: "studio-a", requestId: "req_ok", serverTimestamp: "TS" });
  assert.equal(res3.action, "confirmed");
});

test("processBookingRequestCreated is idempotent if request is already aprovado", async () => {
  const db = createInMemoryFirestore({
    "public_booking/studio-a/requests/req_done": {
      slug: "studio-a",
      ownerUid: "owner_1",
      status: "aprovado",
      autoConfirmed: true,
    },
  });
  const res = await processBookingRequestCreated({ db, slug: "studio-a", requestId: "req_done", serverTimestamp: "TS" });
  assert.equal(res.action, "skipped_not_pending");
});

test("appendBusySlot deduplicates and caps at 400", () => {
  const many = Array.from({ length: 405 }, (_, i) => ({
    date: "2026-12-01",
    startTime: `${String(Math.floor(i / 60)).padStart(2, "0")}:${String(i % 60).padStart(2, "0")}`,
    durationMinutes: 15,
    professionalId: "",
  }));
  const updated = appendBusySlot(many, {
    date: "2026-12-01",
    startTime: "00:00",
    durationMinutes: 15,
    professionalId: "",
  });
  assert.equal(updated.length, 400);
  assert.equal(updated[0].startTime, "00:00");
});

test("resolveRequestServices & pickClientMatch edge cases", () => {
  const resolved = resolveRequestServices(
    { serviceId: "missing", serviceName: "Custom", servicePrice: 90, durationMinutes: 50 },
    []
  );
  assert.equal(resolved.resolvedDuration, 50);
  assert.equal(resolved.resolvedPrice, 90);
  assert.equal(resolved.resolvedServiceName, "Custom");

  const picked = pickClientMatch(
    [{ id: "c_arch", name: "Ana", phone: "11999990000", archived: true }],
    "Ana",
    "11999990000"
  );
  assert.equal(picked, null);

  const conflictCancelled = hasScheduleConflict({
    date: "2026-12-20",
    startTime: "10:00",
    durationMinutes: 60,
    appointments: [{ id: "a1", date: "2026-12-20", time: "10:00", duration: 60, status: "cancelado" }],
  });
  assert.equal(conflictCancelled.hasConflict, false);
});

test("processBookingRequestCreated confirms standalone product_order, records Financial transaction, and deducts mirror stock", async () => {
  const nowMs = 1_700_000_000_000;
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true, onlineBookingEnabled: true },
    "users/owner_1/products/prod_1": { id: "prod_1", name: "Óleo de Cutícula", price: 35, qty: 5, forSale: true },
    "users/owner_1/products/prod_2": { id: "prod_2", name: "Sérum Capilar", price: 60, qty: 1, forSale: true },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      busySlots: [],
      products: [
        { id: "prod_1", name: "Óleo de Cutícula", price: 35, qty: 5 },
        { id: "prod_2", name: "Sérum Capilar", price: 60, qty: 1 },
      ],
    },
    "public_booking/studio-a/requests/req_order_1": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "product_order",
      clientName: "Larissa Costa",
      clientPhone: "11977776666",
      products: [
        { productId: "prod_1", name: "Óleo de Cutícula", unitPrice: 1, qty: 2 },
        { productId: "prod_2", name: "Sérum Capilar", unitPrice: 1, qty: 1 },
      ],
      productsTotal: 3,
      date: "",
      time: "",
      status: "pendente",
    },
  });

  const res = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_order_1",
    nowMs,
    serverTimestamp: "TS",
  });

  assert.equal(res.action, "confirmed");
  assert.equal(res.requestType, "product_order");
  assert.equal(res.transactionId, "order_req_order_1");
  assert.equal(db.store.get("users/owner_1/appointments/auto_req_order_1"), undefined);

  // Uses authoritative owner catalog prices (2*35 + 1*60 = 130)
  const tx = db.store.get("users/owner_1/transactions/order_req_order_1");
  assert.equal(tx.type, "entrada");
  assert.equal(tx.value, 130);
  assert.equal(tx.clientId, res.clientId);

  // Stock deducted atomically in owner catalog and mirror (prod_2 reaches 0 and is pruned from mirror)
  assert.equal(db.store.get("users/owner_1/products/prod_1").qty, 3);
  assert.equal(db.store.get("users/owner_1/products/prod_2").qty, 0);
  const mirror = db.store.get("public_booking/studio-a");
  assert.equal(mirror.products.length, 1);
  assert.equal(mirror.products[0].id, "prod_1");
  assert.equal(mirror.products[0].qty, 3);
  assert.equal(mirror.busySlots.length, 0);

  const req = db.store.get("public_booking/studio-a/requests/req_order_1");
  assert.equal(req.status, "aprovado");
  assert.equal(req.stockDeducted, true);
  assert.equal(req.productsTotal, 130);
});

test("processBookingRequestCreated attaches add-on products to service_booking and rejects on insufficient stock", async () => {
  const nowMs = 1_700_000_000_000;
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true },
    "users/owner_1/services/srv_1": { id: "srv_1", name: "Manicure", price: 50, durationMinutes: 45 },
    "users/owner_1/products/prod_1": { id: "prod_1", name: "Creme Hidratante", price: 40, qty: 2, forSale: true },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      busySlots: [],
      products: [{ id: "prod_1", name: "Creme Hidratante", price: 40, qty: 2 }],
    },
    "public_booking/studio-a/requests/req_hybrid_ok": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "service_booking",
      clientName: "Renata",
      clientPhone: "11955554444",
      serviceId: "srv_1",
      serviceName: "Manicure",
      servicePrice: 50,
      durationMinutes: 45,
      products: [{ productId: "prod_1", name: "Creme Hidratante", unitPrice: 40, qty: 2 }],
      productsTotal: 80,
      date: "2026-12-24",
      time: "10:00",
      status: "pendente",
    },
    "public_booking/studio-a/requests/req_stock_fail": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "product_order",
      clientName: "Aline",
      clientPhone: "11944443333",
      products: [{ productId: "prod_1", name: "Creme Hidratante", unitPrice: 40, qty: 3 }],
      productsTotal: 120,
      date: "",
      time: "",
      status: "pendente",
    },
  });

  // First request asking qty=3 when only 2 available -> rejected_stock cleanly without modifying stock
  const failRes = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_stock_fail",
    nowMs,
    serverTimestamp: "TS",
  });
  assert.equal(failRes.action, "rejected_stock");
  assert.equal(db.store.get("public_booking/studio-a/requests/req_stock_fail").status, "recusado");
  assert.equal(db.store.get("users/owner_1/products/prod_1").qty, 2);

  // Hybrid booking taking qty=2 -> confirms combined service (50) + product (80) = 130
  const okRes = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_hybrid_ok",
    nowMs,
    serverTimestamp: "TS",
  });
  assert.equal(okRes.action, "confirmed");
  assert.equal(okRes.requestType, "service_booking");
  const appt = db.store.get("users/owner_1/appointments/auto_req_hybrid_ok");
  assert.equal(appt.value, 130);
  assert.equal(appt.productsTotal, 80);
  assert.equal(appt.stockDeducted, true);
  assert.equal(appt.products.length, 1);
  assert.equal(db.store.get("users/owner_1/products/prod_1").qty, 0);

  const aggCheck = resolveRequestProducts(
    { products: [{ productId: "p1", name: "A", qty: 2 }, { productId: "p1", name: "A", qty: 1 }] },
    [{ id: "p1", name: "A", price: 10, qty: 5, forSale: true }],
    { strictCatalog: true }
  );
  assert.equal(aggCheck.entries.length, 1);
  assert.equal(aggCheck.entries[0].qty, 3);
  assert.equal(aggCheck.productsTotal, 30);
});

test("resolveEffectivePrice, computeItemAdvanceDeposit, and catalog resolution handle promo and fixed/percent deposits", () => {
  const {
    resolveEffectivePrice,
    computeItemAdvanceDeposit,
    resolveExpectedRequestAdvance,
  } = core;

  assert.equal(resolveEffectivePrice({ price: 100, promoEnabled: true, promoPrice: 75 }), 75);
  assert.equal(resolveEffectivePrice({ price: 100, promoEnabled: false, promoPrice: 75 }), 100);
  assert.equal(resolveEffectivePrice({ price: 100, promoEnabled: true, promoPrice: 120 }), 100);

  // Fixed deposit uses promo effective price and caps at effective price
  assert.equal(
    computeItemAdvanceDeposit({ price: 100, promoEnabled: true, promoPrice: 40, advanceEnabled: true, advanceType: "fixed", advanceValue: 50 }),
    40
  );
  // Percent deposit calculates % over effective price
  assert.equal(
    computeItemAdvanceDeposit({ price: 100, promoEnabled: true, promoPrice: 80, advanceEnabled: true, advanceType: "percent", advanceValue: 25 }),
    20
  );

  const resolvedSvc = resolveRequestServices(
    { services: [{ serviceId: "s1", name: "Design", price: 999, durationMinutes: 40 }] },
    [{ id: "s1", name: "Design", price: 120, promoEnabled: true, promoPrice: 90, advanceEnabled: true, advanceType: "percent", advanceValue: 30, durationMinutes: 45 }]
  );
  assert.equal(resolvedSvc.resolvedPrice, 90);
  assert.equal(resolvedSvc.expectedAdvanceAmount, 27);

  const resolvedProd = resolveRequestProducts(
    { products: [{ productId: "p1", name: "Óleo", unitPrice: 999, qty: 2 }] },
    [{ id: "p1", name: "Óleo", price: 50, promoEnabled: true, promoPrice: 40, qty: 5, forSale: true, advanceEnabled: true, advanceType: "fixed", advanceValue: 10 }],
    { strictCatalog: true }
  );
  assert.equal(resolvedProd.productsTotal, 80);
  assert.equal(resolvedProd.expectedAdvanceAmount, 20);

  assert.equal(
    resolveExpectedRequestAdvance({
      settings: { pixEnabled: true },
      resolvedServices: resolvedSvc,
      resolvedProducts: resolvedProd,
    }),
    47
  );
  assert.equal(
    resolveExpectedRequestAdvance({
      settings: { pixEnabled: false },
      resolvedServices: resolvedSvc,
      resolvedProducts: resolvedProd,
    }),
    0
  );
});

test("processBookingRequestCreated pauses for advance PIX until verifiedPixPaid and settles partial payment + advpix tx", async () => {
  const nowMs = 1_700_000_500_000;
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true, onlineBookingEnabled: true, pixEnabled: true, pixMode: "mercadopago" },
    "users/owner_1/services/srv_1": {
      id: "srv_1",
      name: "Progressiva",
      price: 200,
      promoEnabled: true,
      promoPrice: 150,
      advanceEnabled: true,
      advanceType: "percent",
      advanceValue: 30,
      durationMinutes: 90,
    },
    "users/owner_1/products/prod_1": {
      id: "prod_1",
      name: "Máscara",
      price: 60,
      promoEnabled: true,
      promoPrice: 50,
      advanceEnabled: true,
      advanceType: "fixed",
      advanceValue: 15,
      qty: 4,
      forSale: true,
    },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      pixEnabled: true,
      busySlots: [],
      products: [{ id: "prod_1", name: "Máscara", price: 50, qty: 4 }],
    },
    "public_booking/studio-a/requests/req_pix_1": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "service_booking",
      clientName: "Juliana",
      clientPhone: "11988880000",
      serviceId: "srv_1",
      serviceName: "Progressiva",
      servicePrice: 150,
      durationMinutes: 90,
      products: [{ productId: "prod_1", name: "Máscara", unitPrice: 50, qty: 1 }],
      productsTotal: 50,
      advanceAmount: 60,
      pixMode: "mercadopago",
      pixStatus: "awaiting_payment",
      date: "2026-12-28",
      time: "14:00",
      status: "pendente",
    },
  });

  // Without verifiedPixPaid -> skipped_awaiting_pix (expected 30% of 150 + 15 = 60)
  const paused = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_pix_1",
    nowMs,
    serverTimestamp: "TS",
  });
  assert.equal(paused.action, "skipped_awaiting_pix");
  assert.equal(paused.expectedAdvanceAmount, 60);
  assert.equal(db.store.get("users/owner_1/appointments/auto_req_pix_1"), undefined);

  // With verifiedPixPaid -> confirms appointment (total 200, paidValue 60, status parcial) and creates advpix_ transaction
  const paidRes = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_pix_1",
    nowMs,
    serverTimestamp: "TS",
    verifiedPixPaid: true,
    paidAmount: 60,
    mpPaymentId: "mp_999",
  });
  assert.equal(paidRes.action, "confirmed");
  assert.equal(paidRes.pixPaidAmount, 60);

  const appt = db.store.get("users/owner_1/appointments/auto_req_pix_1");
  assert.equal(appt.value, 200);
  assert.equal(appt.paidValue, 60);
  assert.equal(appt.paymentStatus, "parcial");

  const tx = db.store.get("users/owner_1/transactions/advpix_req_pix_1");
  assert.equal(tx.type, "entrada");
  assert.equal(tx.value, 60);
  assert.equal(tx.paymentMethod, "Pix");
  assert.equal(tx.appointmentId, "auto_req_pix_1");

  const req = db.store.get("public_booking/studio-a/requests/req_pix_1");
  assert.equal(req.status, "aprovado");
  assert.equal(req.pixStatus, "paid");
  assert.equal(req.mpPaymentId, "mp_999");
  assert.equal(db.store.get("users/owner_1/products/prod_1").qty, 3);
});

test("processBookingRequestCreated splits product_order PIX deposit and remaining balance transactions cleanly", async () => {
  const nowMs = 1_700_000_600_000;
  const db = createInMemoryFirestore({
    "subscriptions/owner_1": { status: "active", planType: "business_mensal", validUntil: 0 },
    "users/owner_1/settings/1": { autoConfirmOnlineBooking: true, onlineBookingEnabled: true, pixEnabled: true },
    "users/owner_1/products/prod_1": {
      id: "prod_1",
      name: "Kit Escova",
      price: 120,
      promoEnabled: true,
      promoPrice: 100,
      advanceEnabled: true,
      advanceType: "percent",
      advanceValue: 40,
      qty: 5,
      forSale: true,
    },
    "public_booking/studio-a": {
      slug: "studio-a",
      ownerUid: "owner_1",
      enabled: true,
      autoConfirmOnlineBooking: true,
      pixEnabled: true,
      products: [{ id: "prod_1", name: "Kit Escova", price: 100, qty: 5 }],
      busySlots: [],
    },
    "public_booking/studio-a/requests/req_ord_pix": {
      slug: "studio-a",
      ownerUid: "owner_1",
      requestType: "product_order",
      clientName: "Bianca",
      clientPhone: "11933332222",
      products: [{ productId: "prod_1", name: "Kit Escova", unitPrice: 100, qty: 1 }],
      productsTotal: 100,
      advanceAmount: 40,
      pixStatus: "awaiting_payment",
      date: "",
      time: "",
      status: "pendente",
    },
  });

  const confirmed = await processBookingRequestCreated({
    db,
    slug: "studio-a",
    requestId: "req_ord_pix",
    nowMs,
    serverTimestamp: "TS",
    verifiedPixPaid: true,
    paidAmount: 40,
    mpPaymentId: "mp_ord_1",
  });
  assert.equal(confirmed.action, "confirmed");
  assert.equal(confirmed.requestType, "product_order");

  const advTx = db.store.get("users/owner_1/transactions/advpix_req_ord_pix");
  const remTx = db.store.get("users/owner_1/transactions/order_req_ord_pix");
  assert.equal(advTx.value, 40);
  assert.equal(advTx.paymentMethod, "Pix");
  assert.equal(remTx.value, 60);
  assert.match(remTx.desc, /Saldo pedido online/);
});


