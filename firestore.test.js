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

test("Unauthenticated user cannot read or write tasks, alerts, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/island_alerts`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/assistant_messages`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set({
      userId: ALICE_UID,
      title: "Unauthorized",
      notes: "",
      category: "WORK",
      priority: "HIGH",
      dueTimeLabel: "09:00",
      durationMinutes: 25,
      focusMinutesLogged: 0,
      completed: false,
      aiSuggested: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: Kotlin-aligned task create, partial updates, and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const taskRef = aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1");

  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Review sprint desain",
      notes: "Cek komponen Dynamic Island",
      category: "WORK",
      priority: "HIGH",
      dueTimeLabel: "10:00",
      durationMinutes: 30,
      focusMinutesLogged: 0,
      completed: false,
      aiSuggested: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection matches Kotlin query
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).get());

  // Partial update: toggle completed
  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: log focus minutes
  await assertSucceeds(
    taskRef.update({
      focusMinutesLogged: 25,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update: edit details including title, dueTimeLabel, and completion status
  await assertSucceeds(
    taskRef.update({
      title: "Review sprint desain final",
      notes: "Siapkan presentasi",
      category: "WORK",
      priority: "MEDIUM",
      dueTimeLabel: "11:00",
      durationMinutes: 45,
      completed: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject tampering immutable createdAt
  await assertFails(
    taskRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_ghost").set({
      id: "task_ghost",
      userId: ALICE_UID,
      title: "Invalid ID field",
      notes: "",
      category: "WORK",
      priority: "HIGH",
      dueTimeLabel: "09:00",
      durationMinutes: 25,
      focusMinutesLogged: 0,
      completed: false,
      aiSuggested: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_future").set({
      userId: ALICE_UID,
      title: "Future task",
      notes: "",
      category: "WORK",
      priority: "LOW",
      dueTimeLabel: "09:00",
      durationMinutes: 25,
      focusMinutesLogged: 0,
      completed: false,
      aiSuggested: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated owner: island_alerts and assistant_messages rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const alertRef = aliceDb.collection(`users/${ALICE_UID}/island_alerts`).doc("alert_1");
  await assertSucceeds(
    alertRef.set({
      userId: ALICE_UID,
      sourceApp: "Orbit AI",
      title: "Waktunya fokus 25 menit",
      summary: "Mulai sesi fokus untuk tugas prioritas tinggi.",
      kind: "REMINDER",
      dismissed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alertRef.update({
      dismissed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const msgRef = aliceDb.collection(`users/${ALICE_UID}/assistant_messages`).doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "USER",
      content: "Atur jadwalku hari ini",
      suggestedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Messages are append-only (no update)
  await assertFails(msgRef.update({ content: "Edited" }));
});

test("Cross-user isolation: Bob cannot access or modify Alice's collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection(`users/${ALICE_UID}/tasks`).doc("alice_task").set({
      userId: ALICE_UID,
      title: "Alice Private Task",
      notes: "",
      category: "PERSONAL",
      priority: "HIGH",
      dueTimeLabel: "08:00",
      durationMinutes: 20,
      focusMinutesLogged: 0,
      completed: false,
      aiSuggested: false,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").delete());
});
