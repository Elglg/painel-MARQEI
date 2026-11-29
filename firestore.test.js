const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write user clients", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("clients").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("clients").doc("c1").set({ name: "Maria" }));
});

test("Authenticated user: Alice can read and write her own clients", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("clients").doc("c1").set({ name: "Maria" }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("clients").get());
});

test("Cross-user protection: Bob cannot read or write Alice's clients or appointments", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clients").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clients").doc("c1").set({ name: "Hacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("appointments").get());
});

test("Closed root: cannot read or write to arbitrary collections outside user namespace", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("clients").get());
});

test("Subscription access: Alice can initialize her own trial and report Pix payment, but cannot self-activate", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("subscriptions").doc(ALICE_UID).set({
    status: "trial",
    planType: "trial"
  }));
  await assertSucceeds(aliceDb.collection("subscriptions").doc(ALICE_UID).update({
    paymentReported: true,
    paymentReportedAt: 123456,
    updatedAt: 123456
  }));
  await assertFails(aliceDb.collection("subscriptions").doc(ALICE_UID).update({
    status: "active",
    planType: "vitalicio"
  }));
  await assertSucceeds(aliceDb.collection("subscriptions").doc(ALICE_UID).get());
});

test("Subscription isolation: Bob cannot read or write Alice's subscription", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("subscriptions").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("subscriptions").doc(ALICE_UID).set({ status: "active" }));
});

test("App config: Authenticated user can read Pix config but cannot modify it", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("app_config").doc("payment").get());
  await assertFails(aliceDb.collection("app_config").doc("payment").set({ pixKey: "hacker" }));
});

const safeTimestamp = () => new Date(Date.now() - 1000);

test("Admin privileges: Admin (becca2julia@gmail.com) can manage app_config and all subscriptions", async () => {
  const adminDb = testEnv.authenticatedContext("admin_uid", { email: "becca2julia@gmail.com" }).firestore();
  await assertSucceeds(adminDb.collection("app_config").doc("payment").set({
    pixKey: "becca2julia@gmail.com",
    monthlyPrice: 29.90
  }));
  await assertSucceeds(adminDb.collection("subscriptions").doc(ALICE_UID).set({
    status: "active",
    notes: "Liberado pelo admin"
  }));
  await assertSucceeds(adminDb.collection("subscriptions").doc(ALICE_UID).get());
});

function buildValidPublicBooking(ownerUid, slug, enabled = true) {
  return {
    slug,
    ownerUid,
    enabled,
    businessName: "Studio Alice",
    businessSubtitle: "Beleza e Bem-estar",
    workingDays: [1, 2, 3, 4, 5, 6],
    startHour: "08:00",
    endHour: "19:00",
    slotStepMinutes: 30,
    minAdvanceHours: 2,
    maxDaysAhead: 30,
    services: [{ id: "srv_1", name: "Manicure", price: 50, durationMinutes: 60 }],
    busySlots: [{ date: "2026-12-01", startTime: "10:00", durationMinutes: 60 }],
    updatedAt: safeTimestamp()
  };
}

function buildValidBookingRequest(ownerUid, slug) {
  return {
    slug,
    ownerUid,
    clientName: "Maria Silva",
    clientPhone: "11999998888",
    serviceId: "srv_1",
    serviceName: "Manicure",
    servicePrice: 50,
    durationMinutes: 60,
    date: "2026-12-01",
    time: "14:00",
    notes: "Prefiro esmalte claro",
    status: "pendente",
    source: "web_link",
    createdAt: safeTimestamp(),
    updatedAt: safeTimestamp()
  };
}

test("Public booking profile: owner can publish, public can get when enabled, nobody can list all slugs or hijack", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", true))
  );

  // Public can read single enabled booking page by exact slug
  await assertSucceeds(unauthDb.collection("public_booking").doc("studio-alice").get());

  // Public CANNOT list/scrape all booking profiles
  await assertFails(unauthDb.collection("public_booking").get());
  await assertFails(bobDb.collection("public_booking").get());

  // Owner CAN query their own booking profile
  await assertSucceeds(
    aliceDb.collection("public_booking").where("ownerUid", "==", ALICE_UID).get()
  );

  // Bob CANNOT overwrite or delete Alice's slug
  await assertFails(
    bobDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(BOB_UID, "studio-alice", true))
  );
  await assertFails(bobDb.collection("public_booking").doc("studio-alice").delete());

  // When disabled, public CANNOT read it, while owner still can
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", false))
  );
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").get());
  await assertSucceeds(aliceDb.collection("public_booking").doc("studio-alice").get());
});

test("Public booking requests: public create-only when enabled, zero public read, strict validation & owner-only approval", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", true))
  );

  const reqRefUnauth = unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_001");
  // Public can submit a valid pending request
  await assertSucceeds(reqRefUnauth.set(buildValidBookingRequest(ALICE_UID, "studio-alice")));

  // Public and other users CANNOT read or list booking requests (PII protection)
  await assertFails(reqRefUnauth.get());
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").collection("requests").get());
  await assertFails(bobDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_001").get());
  await assertFails(bobDb.collection("public_booking").doc("studio-alice").collection("requests").where("ownerUid", "==", ALICE_UID).get());

  // Public CANNOT overwrite, update, delete, inject ghost fields, spoof ownerUid, or pre-approve
  await assertFails(reqRefUnauth.update({ status: "aprovado" }));
  await assertFails(reqRefUnauth.delete());
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_ghost").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      isAdmin: true
    })
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_preapproved").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      status: "aprovado"
    })
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_spoof_uid").set(
      buildValidBookingRequest(BOB_UID, "studio-alice")
    )
  );

  // Alice (owner) CAN list and approve the request
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").collection("requests").where("ownerUid", "==", ALICE_UID).get()
  );
  const reqRefAlice = aliceDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_001");
  await assertSucceeds(
    reqRefAlice.update({
      status: "aprovado",
      appointmentId: "appt_1",
      clientId: "client_1",
      updatedAt: safeTimestamp()
    })
  );

  // Terminal state lock: once approved, cannot transition again
  await assertFails(
    reqRefAlice.update({
      status: "recusado",
      updatedAt: safeTimestamp()
    })
  );

  // When link is disabled, public CANNOT submit new requests
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", false))
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_disabled").set(
      buildValidBookingRequest(ALICE_UID, "studio-alice")
    )
  );
});

test("Team professionals: strictly isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_1").set({
      name: "Camila",
      specialty: "Lashes",
      commissionPercent: 40
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("professionals").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_1").set({ name: "Hack" })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("professionals").get()
  );
});

test("Public booking multi-professional: optional sanitized professionals and immutable request professional selection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      professionals: [{ id: "prof_1", name: "Camila", specialty: "Manicure", colorHex: "#FF6B00" }]
    })
  );

  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      professionals: ["invalid-string-entry"]
    })
  );

  const reqWithProfRef = unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_prof_1");
  await assertSucceeds(
    reqWithProfRef.set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      professionalId: "prof_1",
      professionalName: "Camila"
    })
  );

  const ownerReqRef = aliceDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_prof_1");
  await assertFails(
    ownerReqRef.update({
      status: "aprovado",
      professionalId: "prof_other",
      updatedAt: safeTimestamp()
    })
  );

  await assertSucceeds(
    ownerReqRef.update({
      status: "aprovado",
      appointmentId: "appt_prof_1",
      clientId: "client_1",
      updatedAt: safeTimestamp()
    })
  );
});


