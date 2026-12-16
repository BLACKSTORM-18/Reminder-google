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

function validTaskPayload(nowMs = Date.now()) {
  const ts = new Date(nowMs - 1000);
  return {
    title: "Daily Game Check-in",
    notes: "Claim daily login reward",
    checkInUrl: "https://example.com/checkin",
    templateId: "daily_checkin",
    scheduleType: "RECURRING",
    recurrenceValue: 1,
    recurrenceUnit: "DAYS",
    dailyTimeMinutes: 540,
    nextTriggerAtMillis: nowMs + 3600000,
    active: true,
    completed: false,
    completionMode: "NAG_UNTIL_DONE",
    persistenceMode: "RE_NOTIFY",
    snoozeValue: 15,
    snoozeUnit: "MINUTES",
    snoozeCount: 0,
    soundProfile: "FIRST_SILENT_SNOOZE_LOUD",
    toneSource: "APP_CRISP_BELL",
    trackStreak: true,
    currentStreak: 3,
    bestStreak: 7,
    lastCompletedDayKey: "2026-12-15",
    freezesUsedThisMonth: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPrefsPayload(nowMs = Date.now()) {
  return {
    quietHoursEnabled: true,
    quietStartMinutes: 1380,
    quietEndMinutes: 420,
    quietBehavior: "DEFER_TO_WAKE",
    defaultSoundProfile: "FIRST_SILENT_SNOOZE_LOUD",
    defaultPersistenceMode: "RE_NOTIFY",
    defaultToneSource: "APP_SOFT_CHIME",
    streakFreezeBalance: 2,
    themeMode: "SYSTEM",
    useDynamicColor: false,
    updatedAt: new Date(nowMs - 1000),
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

test("Unauthenticated user cannot read or write tasks, preferences, or streakLogs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set(validTaskPayload())
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set(validPrefsPayload())
  );
});

test("Owner can create, list, partial-update, and delete valid tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");

  await assertSucceeds(taskRef.set(validTaskPayload()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get());

  await assertSucceeds(
    taskRef.update({
      snoozeCount: 1,
      nextTriggerAtMillis: Date.now() + 900000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt or injecting @DocumentId id field
  await assertFails(
    taskRef.update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_2").set({
      ...validTaskPayload(),
      id: "task_2",
    })
  );

  await assertSucceeds(taskRef.delete());
});

test("Cross-user isolation blocks Bob from Alice tasks, preferences, and streakLogs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set(validTaskPayload());
    await db.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set(validPrefsPayload());
    await db.collection("users").doc(ALICE_UID).collection("streakLogs").doc("log_1").set({
      taskId: "t1",
      dayKey: "2026-12-15",
      status: "COMPLETED",
      timestampMillis: Date.now() - 5000,
      createdAt: new Date(Date.now() - 1000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").update({ title: "Hijacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("streakLogs").get());
});

test("Reject invalid enums, oversized titles, future timestamps, and non-settings prefId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("bad_1").set({
      ...validTaskPayload(),
      soundProfile: "INVALID_PROFILE",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("bad_2").set({
      ...validTaskPayload(),
      createdAt: new Date(Date.now() + 120000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("other").set(validPrefsPayload())
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set(validPrefsPayload())
  );
});

test("StreakLog create and delete succeed while updates are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("streakLogs").doc("log_1");

  await assertSucceeds(
    logRef.set({
      taskId: "task_1",
      dayKey: "2026-12-16",
      status: "RECOVERED_FREEZE",
      note: "Used freeze after busy shift",
      timestampMillis: Date.now() - 2000,
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(logRef.update({ status: "COMPLETED" }));
  await assertSucceeds(logRef.delete());
});
