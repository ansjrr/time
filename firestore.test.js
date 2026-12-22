const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CHARLIE_UID = "charlie_uid_303";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

// =========================================================================
// 1. PERSONAL ALARMS (/users/{userId}/alarms/{alarmId})
// =========================================================================

test("Alarms: unauthenticated access denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("alarms").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").set({
      time: "07:30",
      label: "الفجر",
      days: [0, 1, 2, 3, 4],
      tone: "radar",
      enabled: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Alarms: owner CRUD succeeds and cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // List empty subcollection succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("alarms").get());

  // Create valid alarm matching Kotlin AlarmRepository payload (no 'id' field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").set({
      time: "06:30",
      label: "",
      days: [0, 1, 2, 3, 4],
      tone: "default",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").update({
      enabled: false,
      tone: "twinbell",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId 'id' field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_2").set({
      id: "alarm_2",
      time: "08:00",
      label: "",
      days: [0],
      tone: "radar",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alarms").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").update({
      enabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").delete()
  );
});

// =========================================================================
// 2. USER PROFILES (/profiles/{username})
// =========================================================================

test("Profiles: claim username, exact lookup allowed, bulk scraping denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("profiles").doc("alice_dev").set({
      username: "alice_dev",
      uid: ALICE_UID,
      pinHash: "a".repeat(64),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can query her own profile by uid
  await assertSucceeds(
    aliceDb.collection("profiles").where("uid", "==", ALICE_UID).get()
  );

  // Bob can look up exact handle 'alice_dev'
  await assertSucceeds(bobDb.collection("profiles").doc("alice_dev").get());

  // Bob CANNOT scrape all profiles or query Alice's uid
  await assertFails(bobDb.collection("profiles").get());
  await assertFails(bobDb.collection("profiles").where("uid", "==", ALICE_UID).get());

  // Bob CANNOT spoof or overwrite Alice's handle
  await assertFails(
    bobDb.collection("profiles").doc("alice_dev").set({
      username: "alice_dev",
      uid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("profiles").doc("bob_spoof").set({
      username: "bob_spoof",
      uid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

// =========================================================================
// 3. CONNECTIONS (/connections/{connId})
// =========================================================================

test("Connections: request, receiver approve, scoped list, non-participant denied", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("profiles").doc("alice_1").set({
      username: "alice_1",
      uid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("profiles").doc("bob_2").set({
      username: "bob_2",
      uid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const connId = `${ALICE_UID}__${BOB_UID}`;

  // Alice sends pending request to Bob
  await assertSucceeds(
    aliceDb.collection("connections").doc(connId).set({
      fromUid: ALICE_UID,
      fromUsername: "alice_1",
      toUid: BOB_UID,
      toUsername: "bob_2",
      participantUids: [ALICE_UID, BOB_UID],
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice CANNOT self-approve her own outgoing request
  await assertFails(
    aliceDb.collection("connections").doc(connId).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Charlie cannot read or list Alice-Bob connection
  await assertFails(charlieDb.collection("connections").doc(connId).get());
  await assertFails(charlieDb.collection("connections").get());

  // Scoped participant query succeeds
  await assertSucceeds(
    bobDb.collection("connections").where("participantUids", "array-contains", BOB_UID).get()
  );

  // Bob approves the pending request
  await assertSucceeds(
    bobDb.collection("connections").doc(connId).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// =========================================================================
// 4. REMOTE RINGS (/rings/{ringId})
// =========================================================================

test("Rings: only approved contacts can ring, only receiver can dismiss, terminal lock enforced", async () => {
  const now = new Date(Date.now() - 5000);
  const connId = `${ALICE_UID}__${BOB_UID}`;
  const pendingConnId = `${ALICE_UID}__${CHARLIE_UID}`;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("connections").doc(connId).set({
      fromUid: ALICE_UID,
      fromUsername: "alice_1",
      toUid: BOB_UID,
      toUsername: "bob_2",
      participantUids: [ALICE_UID, BOB_UID],
      status: "approved",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("connections").doc(pendingConnId).set({
      fromUid: ALICE_UID,
      fromUsername: "alice_1",
      toUid: CHARLIE_UID,
      toUsername: "charlie_3",
      participantUids: [ALICE_UID, CHARLIE_UID],
      status: "pending",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Ringing a PENDING connection MUST FAIL
  await assertFails(
    aliceDb.collection("rings").doc("ring_unapproved").set({
      connectionId: pendingConnId,
      fromUid: ALICE_UID,
      fromUsername: "alice_1",
      toUid: CHARLIE_UID,
      toUsername: "charlie_3",
      participantUids: [ALICE_UID, CHARLIE_UID],
      status: "ringing",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ringing an APPROVED connection succeeds
  await assertSucceeds(
    aliceDb.collection("rings").doc("ring_1").set({
      connectionId: connId,
      fromUid: ALICE_UID,
      fromUsername: "alice_1",
      toUid: BOB_UID,
      toUsername: "bob_2",
      participantUids: [ALICE_UID, BOB_UID],
      status: "ringing",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scoped listener query matches Kotlin repository
  await assertSucceeds(
    bobDb.collection("rings").where("participantUids", "array-contains", BOB_UID).get()
  );

  // Unfiltered list fails
  await assertFails(bobDb.collection("rings").get());

  // Sender CANNOT dismiss on behalf of receiver
  await assertFails(
    aliceDb.collection("rings").doc("ring_1").update({
      status: "dismissed",
      dismissedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Charlie cannot read ring_1
  await assertFails(charlieDb.collection("rings").doc("ring_1").get());

  // Receiver (Bob) dismisses ring_1 -> succeeds
  await assertSucceeds(
    bobDb.collection("rings").doc("ring_1").update({
      status: "dismissed",
      dismissedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: once dismissed, Bob cannot re-open or alter it
  await assertFails(
    bobDb.collection("rings").doc("ring_1").update({
      status: "ringing",
      dismissedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete ring forbidden
  await assertFails(aliceDb.collection("rings").doc("ring_1").delete());
});
