const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTimestamp() {
  return new Date(Date.now() - 1000);
}

function validProfile(uid, overrides = {}) {
  const ts = pastTimestamp();
  return {
    userId: uid,
    displayName: "Alice Creator",
    email: "alice@example.com",
    studioHandle: "@alice",
    plan: "free",
    isPremium: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validUpgrade(uid, overrides = {}) {
  return {
    userId: uid,
    plan: "pro_studio",
    billingProvider: "google_play_billing",
    status: "completed",
    amountUsd: 9.99,
    createdAt: pastTimestamp(),
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write /users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
});

test("Authenticated user can register own profile and read it", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated user cannot list /users or read another user's profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfile(BOB_UID, { email: "bob@example.com" }));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).set(validProfile(BOB_UID)));
});

test("Shadow update with ghost field or inconsistent plan/isPremium is rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { plan: "free", isPremium: true }))
  );
});

test("Authenticated user can upgrade own registered profile and log immutable upgrade receipt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "pro_studio",
      isPremium: true,
      updatedAt: pastTimestamp(),
    })
  );

  const upgradeRef = aliceDb.collection("users").doc(ALICE_UID).collection("upgrades").doc("upg_001");
  await assertSucceeds(upgradeRef.set(validUpgrade(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("upgrades").get());

  // Upgrades are append-only
  await assertFails(upgradeRef.update({ amountUsd: 0 }));
  await assertFails(upgradeRef.delete());
});

test("Upgrade fails without registered parent profile or across users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("upgrades").doc("upg_unreg").set(validUpgrade(ALICE_UID))
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfile(BOB_UID));
  });
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("upgrades").doc("upg_bob").set(validUpgrade(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("upgrades").get()
  );
});
