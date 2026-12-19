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

async function grantBusinessSubscription(uid, validUntil = 0) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("subscriptions").doc(uid).set({
      userId: uid,
      status: "active",
      planType: "business_mensal",
      validUntil,
      updatedAt: Date.now()
    });
  });
}

test("Public booking profile: owner can publish, public can get when enabled, nobody can list all slugs or hijack", async () => {
  await grantBusinessSubscription(ALICE_UID);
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
  await grantBusinessSubscription(ALICE_UID);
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
  await grantBusinessSubscription(ALICE_UID);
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
  await grantBusinessSubscription(ALICE_UID);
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

test("Public booking multi-service requests: accepts services array with combined names > 100 chars, rejects invalid services, enforces immutability", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      busySlots: [
        { date: "2026-12-01", startTime: "09:00", durationMinutes: 60, professionalId: "prof_bruno" }
      ],
      professionals: [{ id: "prof_bruno", name: "Bruno", specialty: "Cabelo", colorHex: "#FF6B00" }]
    })
  );

  const longCombinedServiceName = "Corte Masculino Tesoura + Barba Completa Terapia + Hidratacao Profunda + Sobrancelha com Navalha + Finalizacao Premium";
  const reqMultiRef = unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_multi_1");
  await assertSucceeds(
    reqMultiRef.set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      serviceId: "srv_1,srv_2,srv_3",
      serviceName: longCombinedServiceName,
      servicePrice: 135,
      durationMinutes: 90,
      professionalId: "prof_bruno",
      professionalName: "Bruno",
      services: [
        { serviceId: "srv_1", name: "Corte Masculino Tesoura", price: 50, durationMinutes: 30 },
        { serviceId: "srv_2", name: "Barba Completa Terapia", price: 45, durationMinutes: 30 },
        { serviceId: "srv_3", name: "Hidratacao Profunda", price: 40, durationMinutes: 30 }
      ]
    })
  );

  // Invalid services type (not a list of maps) must fail
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_multi_bad").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      services: ["Corte", "Barba"]
    })
  );

  // Owner CANNOT tamper with services array when approving
  const ownerMultiRef = aliceDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_multi_1");
  await assertFails(
    ownerMultiRef.update({
      status: "aprovado",
      services: [{ serviceId: "srv_1", name: "Alterado", price: 1, durationMinutes: 5 }],
      updatedAt: safeTimestamp()
    })
  );

  // Owner CAN approve while preserving services array intact
  await assertSucceeds(
    ownerMultiRef.update({
      status: "aprovado",
      appointmentId: "appt_multi_1",
      clientId: "client_multi_1",
      updatedAt: safeTimestamp()
    })
  );
});

test("Staff Mode isolation: linked professional reads only own schedule & commission, never salon finances/clients/colleagues or writes", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const CAMILA_UID = "camila_789";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@studio.com" }).firestore();
  const camilaDb = testEnv.authenticatedContext(CAMILA_UID, { email: "Camila@TEST.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@other.com" }).firestore();

  const aliceUserRef = aliceDb.collection("users").doc(ALICE_UID);

  // Alice populates salon data: 2 professionals, appointments for both, blocked time, settings, client, transaction
  await assertSucceeds(
    aliceUserRef.collection("professionals").doc("prof_1").set({
      id: "prof_1",
      name: "Camila",
      email: "camila@test.com",
      specialty: "Lashes",
      commissionPercent: 45,
      active: true
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("professionals").doc("prof_2").set({
      id: "prof_2",
      name: "Juliana",
      email: "juliana@test.com",
      specialty: "Unhas",
      commissionPercent: 50,
      active: true
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("appointments").doc("appt_camila").set({
      id: "appt_camila",
      professionalId: "prof_1",
      professionalName: "Camila",
      clientName: "Cliente A",
      date: "2026-12-02",
      time: "10:00",
      totalValue: 180
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("appointments").doc("appt_juliana").set({
      id: "appt_juliana",
      professionalId: "prof_2",
      professionalName: "Juliana",
      clientName: "Cliente B",
      date: "2026-12-02",
      time: "11:00",
      totalValue: 220
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("blocked_times").doc("blk_1").set({
      id: "blk_1",
      date: "2026-12-02",
      startTime: "12:00",
      endTime: "13:00",
      reason: "Almoço"
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("settings").doc("1").set({
      businessName: "Studio Alice",
      workStartHour: "08:00"
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("clients").doc("cli_1").set({
      id: "cli_1",
      name: "Cliente A",
      phone: "11999990000"
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("transactions").doc("tx_1").set({
      id: "tx_1",
      amount: 5000,
      type: "INCOME"
    })
  );

  // Alice can safely check non-existent staff_access/{ownerUid}__prof_1 before creating it (matches client sync)
  await assertSucceeds(
    aliceDb.collection("staff_access").doc(`${ALICE_UID}__prof_1`).get()
  );
  // Bob cannot probe non-existent staff_access docs for Alice's salon
  await assertFails(
    bobDb.collection("staff_access").doc(`${ALICE_UID}__prof_99`).get()
  );

  // Alice creates staff_access and staff_members lookup for camila@test.com
  await assertSucceeds(
    aliceDb.collection("staff_access").doc(`${ALICE_UID}__prof_1`).set({
      ownerUid: ALICE_UID,
      professionalId: "prof_1",
      professionalName: "Camila",
      businessName: "Studio Alice",
      staffEmail: "camila@test.com",
      colorHex: "#FF6B00",
      commissionPercent: 45,
      active: true,
      updatedAt: 1700000000000
    })
  );
  await assertSucceeds(
    aliceUserRef.collection("staff_members").doc("camila@test.com").set({
      professionalId: "prof_1",
      staffEmail: "camila@test.com",
      active: true,
      updatedAt: 1700000000000
    })
  );

  // Bob cannot forge a staff_access doc for Alice's salon
  await assertFails(
    bobDb.collection("staff_access").doc(`${ALICE_UID}__prof_99`).set({
      ownerUid: ALICE_UID,
      professionalId: "prof_99",
      professionalName: "Intruder",
      businessName: "Studio Alice",
      staffEmail: "bob@other.com",
      colorHex: "#000000",
      commissionPercent: 90,
      active: true,
      updatedAt: 1700000000000
    })
  );

  // Camila queries her own staff_access invites using single-field index (case-insensitive email token matches lowercase doc)
  await assertSucceeds(
    camilaDb.collection("staff_access").where("staffEmail", "==", "camila@test.com").get()
  );
  // Bob cannot read Camila's staff_access invite
  await assertFails(
    bobDb.collection("staff_access").where("staffEmail", "==", "camila@test.com").get()
  );

  // Camila CAN read ONLY her own filtered appointments, studio blocked_times, settings, and her own professional doc
  const camilaViewOfAlice = camilaDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    camilaViewOfAlice.collection("appointments").where("professionalId", "==", "prof_1").get()
  );
  await assertSucceeds(
    camilaViewOfAlice.collection("appointments").doc("appt_camila").get()
  );
  await assertSucceeds(camilaViewOfAlice.collection("blocked_times").get());
  await assertSucceeds(camilaViewOfAlice.collection("settings").doc("1").get());
  await assertSucceeds(camilaViewOfAlice.collection("professionals").doc("prof_1").get());

  // Camila CANNOT read unfiltered appointments, Juliana's appointments, or Juliana's professional doc
  await assertFails(camilaViewOfAlice.collection("appointments").get());
  await assertFails(
    camilaViewOfAlice.collection("appointments").where("professionalId", "==", "prof_2").get()
  );
  await assertFails(camilaViewOfAlice.collection("appointments").doc("appt_juliana").get());
  await assertFails(camilaViewOfAlice.collection("professionals").doc("prof_2").get());
  await assertFails(camilaViewOfAlice.collection("professionals").get());

  // Camila CANNOT read salon transactions, clients, services, products, or tombstones
  await assertFails(camilaViewOfAlice.collection("transactions").get());
  await assertFails(camilaViewOfAlice.collection("clients").get());
  await assertFails(camilaViewOfAlice.collection("services").get());
  await assertFails(camilaViewOfAlice.collection("products").get());
  await assertFails(camilaViewOfAlice.collection("tombstones").get());

  // Camila CANNOT modify anything in Alice's workspace (strictly read-only)
  await assertFails(
    camilaViewOfAlice.collection("appointments").doc("appt_camila").update({ totalValue: 999 })
  );
  await assertFails(
    camilaViewOfAlice.collection("professionals").doc("prof_1").update({ commissionPercent: 90 })
  );
  await assertFails(
    camilaViewOfAlice.collection("settings").doc("1").update({ businessName: "Hacked" })
  );

  // When Alice revokes Camila's access (active: false or delete), Camila loses access immediately
  await assertSucceeds(
    aliceUserRef.collection("staff_members").doc("camila@test.com").update({ active: false, updatedAt: 1700000001000 })
  );
  await assertFails(
    camilaViewOfAlice.collection("appointments").where("professionalId", "==", "prof_1").get()
  );
  await assertFails(camilaViewOfAlice.collection("blocked_times").get());
});

test("Plan enforcement: Trial and Individual users cannot use Business features (public_booking, professionals, staff_access, onlineBookingEnabled)", async () => {
  const TRIAL_UID = "trial_user_1";
  const IND_UID = "individual_user_2";
  const trialDb = testEnv.authenticatedContext(TRIAL_UID).firestore();
  const indDb = testEnv.authenticatedContext(IND_UID).firestore();

  // Trial starts without Business access
  await assertSucceeds(trialDb.collection("subscriptions").doc(TRIAL_UID).set({
    userId: TRIAL_UID,
    status: "trial",
    planType: "trial",
    trialEndDate: Date.now() + 7 * 24 * 60 * 60 * 1000
  }));

  // Individual paying user has planType = "mensal"
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(IND_UID).set({
      userId: IND_UID,
      status: "active",
      planType: "mensal",
      validUntil: 0
    });
  });

  for (const [uid, db] of [[TRIAL_UID, trialDb], [IND_UID, indDb]]) {
    // Individual resources remain available (services, settings with onboarding)
    await assertSucceeds(db.collection("users").doc(uid).collection("services").doc("srv_1").set({ name: "Corte", price: 50 }));
    await assertSucceeds(db.collection("users").doc(uid).collection("settings").doc("1").set({
      businessName: "Meu Espaco",
      onboardingWelcomeSeen: true,
      onboardingStatus: "completed",
      onlineBookingEnabled: false
    }));

    // Activating onlineBookingEnabled directly is rejected
    await assertFails(db.collection("users").doc(uid).collection("settings").doc("1").update({
      onlineBookingEnabled: true
    }));

    // Public booking mirror is rejected
    await assertFails(db.collection("public_booking").doc(`slug-${uid}`).set(buildValidPublicBooking(uid, `slug-${uid}`, true)));

    // Team / professionals are rejected
    await assertFails(db.collection("users").doc(uid).collection("professionals").doc("prof_1").set({
      name: "Func",
      active: true
    }));

    // Staff access linking is rejected
    await assertFails(db.collection("staff_access").doc(`${uid}__prof_1`).set({
      ownerUid: uid,
      professionalId: "prof_1",
      professionalName: "Func",
      businessName: "Meu Espaco",
      staffEmail: "func@test.com",
      colorHex: "#FF6B00",
      commissionPercent: 40,
      active: true,
      updatedAt: 1700000000000
    }));
    await assertFails(db.collection("users").doc(uid).collection("staff_members").doc("func@test.com").set({
      professionalId: "prof_1",
      staffEmail: "func@test.com",
      active: true,
      updatedAt: 1700000000000
    }));
  }
});

test("Plan enforcement: expired Business subscription revokes public reads, staff reads, and Business writes", async () => {
  await grantBusinessSubscription(ALICE_UID, Date.now() + 60_000);
  const CAMILA_UID = "camila_789";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const camilaDb = testEnv.authenticatedContext(CAMILA_UID, { email: "camila@test.com" }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", true))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_1").set({
      name: "Camila",
      email: "camila@test.com",
      active: true
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff_members").doc("camila@test.com").set({
      professionalId: "prof_1",
      staffEmail: "camila@test.com",
      active: true,
      updatedAt: 1700000000000
    })
  );

  // Simulate expiration or downgrade to Individual
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "expired",
      planType: "business_mensal",
      validUntil: Date.now() - 10_000
    });
  });

  // Public booking page and staff access are immediately blocked
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").get());
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_exp").set(
    buildValidBookingRequest(ALICE_UID, "studio-alice")
  ));
  await assertFails(camilaDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_1").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_2").set({ name: "Novo" }));

  // Owner cleanup (delete) remains permitted
  await assertSucceeds(aliceDb.collection("public_booking").doc("studio-alice").delete());
});

test("Public booking 2.0 storefront: validates theme colors, images, contacts, gallery <= 4, blocks XSS and Individual plan", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const validJpegData = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD=";

  // Valid 2.0 storefront payload succeeds (including custom backgroundColorHex)
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      businessSubtitle: "Espaco especializado em unhas, cabelo e cuidados personalizados com horario marcado.".repeat(3),
      primaryColorHex: "#0F766E",
      secondaryColorHex: "#18181D",
      backgroundColorHex: "#121218",
      logoDataUrl: validJpegData,
      coverPhotoDataUrl: validJpegData,
      address: "Rua das Flores, 240 - Centro",
      whatsapp: "(11) 98888-7766",
      instagram: "@studio_alice",
      galleryPhotos: [validJpegData, validJpegData]
    })
  );

  // Visitor can read 2.0 storefront metadata when enabled
  const snap = await assertSucceeds(unauthDb.collection("public_booking").doc("studio-alice").get());
  assertSucceeds(Promise.resolve(snap));

  // Invalid hex colors rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      primaryColorHex: "rgb(255,0,0)"
    })
  );
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      backgroundColorHex: "black"
    })
  );
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      backgroundColorHex: "#12"
    })
  );

  // XSS URL in logoDataUrl or galleryPhotos[1] rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      logoDataUrl: "javascript:alert(1)"
    })
  );
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      galleryPhotos: [validJpegData, "javascript:alert(1)"]
    })
  );

  // More than 4 gallery photos rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      galleryPhotos: [validJpegData, validJpegData, validJpegData, validJpegData, validJpegData]
    })
  );

  // Individual plan CANNOT publish 2.0 storefront
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(BOB_UID).set({
      userId: BOB_UID,
      status: "active",
      planType: "mensal",
      validUntil: 0
    });
  });
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("public_booking").doc("studio-bob").set({
      ...buildValidPublicBooking(BOB_UID, "studio-bob", true),
      primaryColorHex: "#FF7A1A",
      backgroundColorHex: "#121218",
      address: "Rua B"
    })
  );
});

test("Business trial security: only Admin can grant trial_business, unlocks Business features, and revokes on expiry or suspension", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid", { email: "becca2julia@gmail.com" }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Regular user CANNOT self-create trial_business
  await assertFails(
    aliceDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "trial_business",
      planType: "business_trial",
      trialEndDate: Date.now() + 7 * 24 * 60 * 60 * 1000
    })
  );

  // Regular user starts with standard Individual trial and CANNOT self-upgrade to trial_business
  await assertSucceeds(
    aliceDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "trial",
      planType: "trial",
      trialEndDate: Date.now() + 7 * 24 * 60 * 60 * 1000
    })
  );
  await assertFails(
    aliceDb.collection("subscriptions").doc(ALICE_UID).update({
      status: "trial_business",
      planType: "business_trial"
    })
  );

  // Admin grants 7-day Business Trial
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "trial_business",
      planType: "business_trial",
      trialStartDate: Date.now(),
      trialEndDate: Date.now() + 7 * 24 * 60 * 60 * 1000,
      validUntil: 0,
      paymentReported: false,
      notes: "Teste Business 7 dias"
    })
  );

  // Alice now has Business access: can publish public_booking & create professionals
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set(buildValidPublicBooking(ALICE_UID, "studio-alice", true))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_1").set({
      name: "Camila",
      active: true
    })
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("studio-alice").get());
  await assertSucceeds(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_trial").set(
      buildValidBookingRequest(ALICE_UID, "studio-alice")
    )
  );

  // When Admin suspends Alice, Business access is immediately revoked
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).update({
      status: "suspended",
      validUntil: 0,
      trialEndDate: 0,
      notes: "Suspenso pelo Dono"
    })
  );
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_2").set({ name: "Bloqueado" })
  );

  // When trial_business is expired, Business access is immediately revoked
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).update({
      status: "trial_business",
      planType: "business_trial",
      trialEndDate: Date.now() - 10_000
    })
  );
  await assertFails(unauthDb.collection("public_booking").doc("studio-alice").get());
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_after_exp").set(
      buildValidBookingRequest(ALICE_UID, "studio-alice")
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("professionals").doc("prof_3").set({ name: "Expirado" })
  );
});

test("Public booking per-weekday hours (dayHours): accepts valid overrides and rejects malformed keys or inverted ranges", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Valid dayHours map (Mon-Fri 08:00-20:00, Sun 08:00-14:00)
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      workingDays: [1, 2, 3, 4, 5, 7],
      startHour: "08:00",
      endHour: "20:00",
      dayHours: {
        "1": { startHour: "08:00", endHour: "20:00" },
        "7": { startHour: "08:00", endHour: "14:00" }
      }
    })
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("studio-alice").get());

  // Invalid weekday key "8" rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      dayHours: { "8": { startHour: "08:00", endHour: "14:00" } }
    })
  );

  // Invalid time format rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      dayHours: { "7": { startHour: "25:00", endHour: "14:00" } }
    })
  );

  // Inverted range (endHour <= startHour) rejected
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      dayHours: { "7": { startHour: "14:00", endHour: "08:00" } }
    })
  );
});

test("Business plan parity: supports trial_business with legacy planType ('trial' or '') and case-insensitive business active plans", async () => {
  const adminDb = testEnv.authenticatedContext("admin_uid", { email: "becca2julia@gmail.com" }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Admin grants trial_business while legacy planType remains "trial"
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "trial_business",
      planType: "trial",
      trialEndDate: Date.now() + 7 * 24 * 60 * 60 * 1000
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("keila-studio-w7xdl1").set(
      buildValidPublicBooking(ALICE_UID, "keila-studio-w7xdl1", true)
    )
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("keila-studio-w7xdl1").get());

  // Admin grants active plan with capitalized "Business_Mensal" or bare "business"
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "active",
      planType: "Business_Mensal",
      validUntil: 0
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("keila-studio-w7xdl1").set(
      buildValidPublicBooking(ALICE_UID, "keila-studio-w7xdl1", true)
    )
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("keila-studio-w7xdl1").get());

  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "active",
      planType: "business",
      validUntil: 0
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("keila-studio-w7xdl1").set(
      buildValidPublicBooking(ALICE_UID, "keila-studio-w7xdl1", true)
    )
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("keila-studio-w7xdl1").get());

  // Trimmed / space-separated Business planType works just like Kotlin UserSubscription.isBusinessPlan()
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      status: "active",
      planType: "  Business Mensal ",
      validUntil: 0
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("keila-studio-w7xdl1").set(
      buildValidPublicBooking(ALICE_UID, "keila-studio-w7xdl1", true)
    )
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("keila-studio-w7xdl1").get());

  // Legacy subscription missing planType cleanly denies Business publish instead of throwing runtime error
  await assertSucceeds(
    adminDb.collection("subscriptions").doc(BOB_UID).set({
      userId: BOB_UID,
      status: "active"
    })
  );
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("public_booking").doc("bob-studio-legacy").set(
      buildValidPublicBooking(BOB_UID, "bob-studio-legacy", true)
    )
  );
});

test("Web Painel MARQEI compatibility: accepts nullable optional fields, int updatedAt, Web contact aliases, and Sunday 0 dayHours", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("public_booking").doc("keila-fidencio-w7xdl1").set({
      slug: "keila-fidencio-w7xdl1",
      ownerUid: ALICE_UID,
      enabled: true,
      businessName: "Keila Fidencio",
      businessSubtitle: null,
      workingDays: [1, 2, 3, 4, 5, 7],
      startHour: "08:00",
      endHour: "20:00",
      dayHours: {
        "0": { start: "08:00", end: "14:00" }
      },
      slotStepMinutes: 30,
      minAdvanceHours: null,
      maxDaysAhead: null,
      services: [{ id: "srv_1", name: "Design", price: 60, durationMinutes: 45 }],
      busySlots: null,
      professionals: null,
      primaryColorHex: null,
      secondaryColorHex: null,
      backgroundColorHex: null,
      logoDataUrl: null,
      coverPhotoDataUrl: null,
      galleryPhotos: null,
      businessWhatsapp: "(11) 99999-8888",
      businessAddress: "Rua A, 100",
      businessInstagram: "@keila",
      bookingBaseUrl: "https://marqeiagendamento.vercel.app",
      updatedAt: Date.now()
    })
  );
  await assertSucceeds(unauthDb.collection("public_booking").doc("keila-fidencio-w7xdl1").get());
});

test("Auto-confirm online booking: Business plan gating, boolean validation, and visitor restrictions", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Business owner can enable autoConfirmOnlineBooking in private settings and public_booking mirror
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("1").set({
      businessName: "Studio Alice",
      onlineBookingEnabled: true,
      autoConfirmOnlineBooking: true
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      autoConfirmOnlineBooking: true
    })
  );

  // Visitor can read autoConfirmOnlineBooking flag on enabled profile
  const snap = await assertSucceeds(unauthDb.collection("public_booking").doc("studio-alice").get());
  if (snap.data()?.autoConfirmOnlineBooking !== true) {
    throw new Error("Expected autoConfirmOnlineBooking === true on public profile");
  }

  // Invalid non-boolean value rejected on public_booking
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      autoConfirmOnlineBooking: "sim"
    })
  );

  // Visitor cannot create a pre-confirmed request (status aprovado or autoConfirmed: true)
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_bypass").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      status: "aprovado",
      autoConfirmed: true
    })
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_ghost_auto").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      autoConfirmed: true
    })
  );

  // Individual user CANNOT enable autoConfirmOnlineBooking in settings/1
  const IND_UID = "ind_auto_test";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(IND_UID).set({
      userId: IND_UID,
      status: "active",
      planType: "mensal",
      validUntil: 0
    });
  });
  const indDb = testEnv.authenticatedContext(IND_UID).firestore();
  await assertFails(
    indDb.collection("users").doc(IND_UID).collection("settings").doc("1").set({
      businessName: "Indiv",
      autoConfirmOnlineBooking: true
    })
  );
  await assertSucceeds(
    indDb.collection("users").doc(IND_UID).collection("settings").doc("1").set({
      businessName: "Indiv",
      autoConfirmOnlineBooking: false
    })
  );
  await assertFails(
    indDb.collection("users").doc(IND_UID).collection("settings").doc("1").update({
      autoConfirmOnlineBooking: true
    })
  );
});

test("Public retail products & product_order requests: mirror validation, standalone order without date/time, immutability, and stockDeducted", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Owner publishes public storefront with retail products
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      products: [
        { id: "prod_1", name: "Oleo de Cuticula", price: 32.5, qty: 8, category: "Cuidados" },
        { id: "prod_2", name: "Serum Reparador", price: 65, qty: 3, category: "Finalizadores" }
      ]
    })
  );

  // Invalid products field (non-map entry) must fail
  await assertFails(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      products: ["Oleo"]
    })
  );

  // Visitor submits service booking + add-on retail product
  await assertSucceeds(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_srv_prod").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      requestType: "service_booking",
      products: [{ productId: "prod_1", name: "Oleo de Cuticula", unitPrice: 32.5, qty: 2 }],
      productsTotal: 65
    })
  );

  // Visitor submits standalone product pickup order without date/time or service
  const standaloneRef = unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_prod_only");
  await assertSucceeds(
    standaloneRef.set({
      slug: "studio-alice",
      ownerUid: ALICE_UID,
      clientName: "Carla Mendes",
      clientPhone: "11988887777",
      requestType: "product_order",
      serviceId: "",
      serviceName: "",
      servicePrice: 0,
      durationMinutes: 0,
      date: "",
      time: "",
      products: [{ productId: "prod_2", name: "Serum Reparador", unitPrice: 65, qty: 1 }],
      productsTotal: 65,
      notes: "Retiro amanha",
      status: "pendente",
      source: "web_link",
      createdAt: safeTimestamp(),
      updatedAt: safeTimestamp()
    })
  );

  // Standalone product_order WITHOUT any products must fail
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_prod_empty").set({
      slug: "studio-alice",
      ownerUid: ALICE_UID,
      clientName: "Carla Mendes",
      clientPhone: "11988887777",
      requestType: "product_order",
      date: "",
      time: "",
      status: "pendente",
      createdAt: safeTimestamp()
    })
  );

  const ownerStandaloneRef = aliceDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_prod_only");
  // Owner cannot tamper with productsTotal or products while approving
  await assertFails(
    ownerStandaloneRef.update({
      status: "aprovado",
      productsTotal: 1,
      updatedAt: safeTimestamp()
    })
  );

  // Owner approves standalone product order and marks stockDeducted = true
  await assertSucceeds(
    ownerStandaloneRef.update({
      status: "aprovado",
      clientId: "client_carla",
      stockDeducted: true,
      updatedAt: safeTimestamp()
    })
  );
});

test("Advance PIX & Mercado Pago secret isolation: owner-only token doc, visitor cannot forge paid status, owner can settle manual PIX", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const staffDb = testEnv.authenticatedContext("staff_uid", { email: "staff@studio.com" }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid", { email: "becca2julia@gmail.com" }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Register active staff member for Alice
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff_members").doc("staff@studio.com").set({
      professionalId: "prof_1",
      staffEmail: "staff@studio.com",
      active: true,
      updatedAt: Date.now()
    })
  );

  // Owner writes and reads Mercado Pago secret token under integrations/mercadopago
  const mpDocRef = aliceDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago");
  await assertSucceeds(
    mpDocRef.set({
      accessToken: "APP_USR-secret-token-1234567890",
      configured: true,
      updatedAt: safeTimestamp()
    })
  );
  await assertSucceeds(mpDocRef.get());

  // Staff, other user (Bob), admin, and unauthenticated visitors CANNOT read or write owner's Mercado Pago token
  await assertFails(staffDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago").get());
  await assertFails(staffDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago").set({ accessToken: "hijack" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago").get());
  await assertFails(adminDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("integrations").doc("mercadopago").get());

  // Owner publishes public_booking profile with PIX configuration & promo/advance services
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("studio-alice").set({
      ...buildValidPublicBooking(ALICE_UID, "studio-alice", true),
      pixEnabled: true,
      pixMode: "manual",
      pixAutoEnabled: true,
      pixKeyType: "cpf",
      pixKey: "12345678900",
      pixRecipientName: "Studio Alice",
      pixCity: "SAO PAULO"
    })
  );

  // Visitor can submit request awaiting PIX deposit
  await assertSucceeds(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_pix_wait").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      advanceAmount: 30,
      pixMode: "manual",
      pixStatus: "awaiting_payment"
    })
  );

  // Visitor CANNOT spoof paid PIX status or server-owned payment fields
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_pix_spoof1").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      advanceAmount: 30,
      pixMode: "mercadopago",
      pixStatus: "paid"
    })
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_pix_spoof2").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      advanceAmount: 30,
      pixMode: "mercadopago",
      pixStatus: "awaiting_payment",
      mpPaymentId: "999999"
    })
  );
  await assertFails(
    unauthDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_pix_spoof3").set({
      ...buildValidBookingRequest(ALICE_UID, "studio-alice"),
      advanceAmount: 30,
      pixMode: "manual",
      pixStatus: "awaiting_payment",
      pixPaidAmount: 30
    })
  );

  const ownerReqRef = aliceDb.collection("public_booking").doc("studio-alice").collection("requests").doc("req_pix_wait");

  // Owner cannot tamper with immutable advanceAmount, pixMode, or mpPaymentId on client update
  await assertFails(
    ownerReqRef.update({
      status: "aprovado",
      advanceAmount: 1,
      updatedAt: safeTimestamp()
    })
  );
  await assertFails(
    ownerReqRef.update({
      status: "aprovado",
      mpPaymentId: "fake_mp_id",
      updatedAt: safeTimestamp()
    })
  );

  // Owner confirms manual PIX receipt and approves booking
  await assertSucceeds(
    ownerReqRef.update({
      status: "aprovado",
      appointmentId: "appt_pix_1",
      clientId: "client_1",
      pixStatus: "paid",
      pixPaidAmount: 30,
      pixPaidAt: Date.now(),
      updatedAt: safeTimestamp()
    })
  );
});

test("Full storefront stress test: 7-day dayHours + 4 galleryPhotos + logo + cover + colors + products + promo + PIX passes create and update under 1000 expressions", async () => {
  await grantBusinessSubscription(ALICE_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const validJpegData = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD=";

  const fullPayload = {
    slug: "conta-2-studio",
    ownerUid: ALICE_UID,
    enabled: true,
    businessName: "Conta 2",
    businessSubtitle: "Barbearia e estética completa com agendamento online.",
    workingDays: [1, 2, 3, 4, 5, 6, 7],
    startHour: "08:00",
    endHour: "19:00",
    dayHours: {
      "1": { startHour: "08:00", endHour: "19:00" },
      "2": { startHour: "08:00", endHour: "19:00" },
      "3": { startHour: "08:00", endHour: "19:00" },
      "4": { startHour: "08:00", endHour: "19:00" },
      "5": { startHour: "08:00", endHour: "20:00" },
      "6": { startHour: "08:00", endHour: "18:00" },
      "7": { startHour: "09:00", endHour: "14:00" }
    },
    slotStepMinutes: 30,
    minAdvanceHours: 2,
    maxDaysAhead: 30,
    services: [
      { id: "srv_1", name: "Corte", price: 35, originalPrice: 50, promoEnabled: true, promoPrice: 35, durationMinutes: 50, advanceEnabled: true, advanceType: "percent", advanceValue: 30 },
      { id: "srv_2", name: "Barba", price: 25, durationMinutes: 30 }
    ],
    products: [
      { id: "prod_1", name: "Pomada Modeladora", price: 45, originalPrice: 60, promoEnabled: true, promoPrice: 45, qty: 10, category: "Finalizadores", advanceEnabled: true, advanceType: "fixed", advanceValue: 20 }
    ],
    busySlots: [
      { date: "2026-12-20", startTime: "10:00", durationMinutes: 50, professionalId: "prof_1" }
    ],
    professionals: [
      { id: "prof_1", name: "Ana Paula", specialty: "Cabeleireira", colorHex: "#D91B5C", photoDataUrl: validJpegData },
      { id: "prof_2", name: "Daniela", specialty: "Barbeiro", colorHex: "#7C3AED", photoDataUrl: validJpegData }
    ],
    primaryColorHex: "#0F766E",
    secondaryColorHex: "#18181D",
    backgroundColorHex: "#121218",
    logoDataUrl: validJpegData,
    coverPhotoDataUrl: validJpegData,
    galleryPhotos: [validJpegData, validJpegData, validJpegData, validJpegData],
    address: "Rua das Palmeiras, 410 - Centro",
    whatsapp: "(11) 98888-7766",
    instagram: "@conta2_studio",
    autoConfirmOnlineBooking: true,
    pixEnabled: true,
    pixMode: "mercadopago",
    pixAutoEnabled: true,
    pixKeyType: "cpf",
    pixKey: "12345678900",
    pixRecipientName: "Conta 2",
    pixCity: "SAO PAULO",
    updatedAt: safeTimestamp()
  };

  // Both initial create and subsequent full update must succeed well under the 1000-expression limit
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("conta-2-studio").set(fullPayload)
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("conta-2-studio").set({
      ...fullPayload,
      businessName: "Conta 2 Premium",
      updatedAt: safeTimestamp()
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_booking").doc("conta-2-studio").set({
      ...fullPayload,
      dayHours: {
        "0": { start: "09:00", end: "14:00" },
        "1": { start: "08:00", end: "19:00" },
        "2": { start: "08:00", end: "19:00" },
        "3": { start: "08:00", end: "19:00" },
        "4": { start: "08:00", end: "19:00" },
        "5": { start: "08:00", end: "20:00" },
        "6": { start: "08:00", end: "18:00" }
      },
      businessAddress: "Rua das Palmeiras, 410",
      bookingBaseUrl: "https://marqeiagendamento.vercel.app",
      updatedAtMs: Date.now(),
      updatedAt: Date.now()
    })
  );
  await assertSucceeds(
    unauthDb.collection("public_booking").doc("conta-2-studio").get()
  );
});



