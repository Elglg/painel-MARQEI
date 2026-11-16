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

