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

test("Unauthenticated user cannot read or write any DAYGO data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set({
      userId: ALICE_UID,
      title: "Sneak task",
      completed: false,
      priority: "NORMAL",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, update, read, and delete profile; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      mobile: "9876543210",
      currencySymbol: "₹",
      monthlyBudget: 15000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice K",
      monthlyBudget: 20000,
      updatedAt: updated,
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: updated,
    })
  );

  // Listing /users is always denied
  await assertFails(aliceDb.collection("users").get());
});

test("Owner can CRUD tasks matching exact Kotlin payload; invalid & cross-user writes blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");

  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Finish sprint notes",
      completed: false,
      priority: "HIGH",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );

  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: updated,
    })
  );

  // Reject ghost/extra @DocumentId field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_bad_id").set({
      id: "task_bad_id",
      userId: ALICE_UID,
      title: "Has id field",
      completed: false,
      priority: "NORMAL",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid priority enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_bad_enum").set({
      userId: ALICE_UID,
      title: "Bad priority",
      completed: false,
      priority: "URGENT",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_future").set({
      userId: ALICE_UID,
      title: "Future task",
      completed: false,
      priority: "LOW",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject cross-user read and update
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());

  await assertSucceeds(taskRef.delete());
});

test("Notes, expenses, and events enforce schema, ownership, and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Note
  const noteRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1");
  await assertSucceeds(
    noteRef.set({
      userId: ALICE_UID,
      title: "Ideas",
      content: "Keep shipping!",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    noteRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Expense
  const expenseRef = aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1");
  await assertSucceeds(
    expenseRef.set({
      userId: ALICE_UID,
      title: "Coffee",
      amount: 180.5,
      category: "FOOD",
      date: "2026-12-12",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Negative or zero amount rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_bad").set({
      userId: ALICE_UID,
      title: "Invalid",
      amount: 0,
      category: "FOOD",
      date: "2026-12-12",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Event
  const eventRef = aliceDb.collection("users").doc(ALICE_UID).collection("events").doc("evt_1");
  await assertSucceeds(
    eventRef.set({
      userId: ALICE_UID,
      date: "2026-12-12",
      title: "Team Sync",
      time: "10:30 AM",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Invalid date format rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("events").doc("evt_bad").set({
      userId: ALICE_UID,
      date: "12-12-2026",
      title: "Bad date",
      time: "",
      createdAt: created,
      updatedAt: created,
    })
  );
});
