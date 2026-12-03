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

test("Unauthenticated user cannot read or write tasks, logs, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/activity_logs`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/assistant_messages`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set({
      userId: ALICE_UID,
      title: "Unauthorized task",
      details: "",
      category: "URGENT",
      energyRequired: "MEDIUM",
      estimatedMinutes: 15,
      firstStep: "Start",
      status: "PENDING",
      agentSteps: [],
      agentDraft: "",
      agentDraftType: "",
      scheduleOrder: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create, update, list, and delete tasks with Kotlin-mirrored payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set({
      userId: ALICE_UID,
      title: "مراجعة التقرير الشهري",
      details: "تجهيز ملخص الأداء وإرساله للفريق",
      category: "URGENT",
      energyRequired: "HIGH",
      estimatedMinutes: 30,
      firstStep: "افتح ملف البيانات وحدد أهم 3 أرقام",
      status: "PENDING",
      agentSteps: ["تحليل الأرقام", "صياغة الملخص"],
      agentDraft: "",
      agentDraftType: "",
      actionChannel: "EMAIL",
      recipient: "manager@company.com",
      subject: "ملخص الأداء الشهري",
      deviceActionType: "NONE",
      deviceActionParam: "",
      scheduleOrder: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).get());

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").update({
      status: "COMPLETED",
      actionChannel: "DEVICE_CONTROL",
      deviceActionType: "TORCH_ON",
      deviceActionParam: "",
      agentDraft: "مرحباً فريق العمل، إليكم ملخص الأداء...",
      agentDraftType: "مسودة إيميل",
      completedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field or @DocumentId 'id' inside payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_2").set({
      id: "task_2",
      userId: ALICE_UID,
      title: "Extra ID field",
      details: "",
      category: "NORMAL",
      energyRequired: "LOW",
      estimatedMinutes: 15,
      firstStep: "",
      status: "PENDING",
      agentSteps: [],
      agentDraft: "",
      agentDraftType: "",
      scheduleOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").delete()
  );
});

test("Cross-user isolation blocks Bob from Alice's subcollections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").set({
      userId: ALICE_UID,
      title: "مهمة خاصة",
      details: "",
      category: "NORMAL",
      energyRequired: "MEDIUM",
      estimatedMinutes: 20,
      firstStep: "ابدأ",
      status: "PENDING",
      agentSteps: [],
      agentDraft: "",
      agentDraftType: "",
      scheduleOrder: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/tasks`).doc("alice_task").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Activity logs and assistant messages enforce ownership and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log_1").set({
      userId: ALICE_UID,
      actor: "AGENT",
      actionType: "BRAIN_DUMP_PARSED",
      title: "تم فرز 3 مهام من الفوضى",
      summary: "صنّف الوكيل أفكارك واقترح خطوة البداية.",
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log_1").update({
      title: "Tampered",
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/assistant_messages`).doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      text: "كيف أنجز مهامي اليوم؟",
      createdAt: now,
    })
  );
});
