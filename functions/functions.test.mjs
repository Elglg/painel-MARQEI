import { test } from "node:test";
import assert from "node:assert/strict";
import core from "./autoConfirmCore.js";
import processor from "./bookingProcessor.js";

const {
  normalizeBrazilDigits,
  hasActiveBusinessPlan,
  resolveRequestServices,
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
