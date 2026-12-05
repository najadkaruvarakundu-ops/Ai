const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sonu_123";
const BOB_UID = "bob_sonu_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validSettingsPayload(ts = pastTime()) {
  return {
    languageMode: "AUTO_BILINGUAL",
    voiceProfileId: "sonu_aurora",
    englishTtsVoiceName: "",
    malayalamTtsVoiceName: "",
    speechRate: 1.0,
    speechPitch: 1.0,
    personalityPreset: "WARM_COMPANION",
    customInstructions: "Be warm and bilingual.",
    autoSpeakEnabled: true,
    autoMemoryEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSessionPayload(ts = pastTime()) {
  return {
    title: "Kochi travel plan",
    lastMessagePreview: "നമസ്കാരം!",
    languageTag: "AUTO_BILINGUAL",
    messageCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMessagePayload(ts = pastTime()) {
  return {
    role: "user",
    content: "നമസ്കാരം സോനു, ഇന്നത്തെ കാലാവസ്ഥ എങ്ങനെ?",
    languageCode: "ml",
    voiceInputUsed: true,
    createdAt: ts,
  };
}

function validMemoryPayload(ts = pastTime()) {
  return {
    fact: "User lives in Kochi and prefers concise Malayalam replies.",
    category: "PREFERENCE",
    source: "AUTO",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write settings, sessions, messages, or memories", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").set(validSettingsPayload())
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
});

test("Owner can create, read, and partially update settings; cross-user and ghost-field writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  const prefRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences");

  // Valid create
  await assertSucceeds(prefRef.set(validSettingsPayload(created)));
  await assertSucceeds(prefRef.get());

  // Valid partial update (mirrors FirestoreSonuRepository.saveSettings)
  await assertSucceeds(
    prefRef.update({
      languageMode: "MALAYALAM",
      personalityPreset: "MALAYALI_BUDDY",
      speechRate: 1.15,
      updatedAt: pastTime(1000),
    })
  );

  // Reject cross-user read & write
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").update({
      languageMode: "ENGLISH",
      updatedAt: pastTime(500),
    })
  );

  // Reject ghost field (Shadow Update Test)
  await assertFails(
    prefRef.update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    prefRef.update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );

  // Reject out-of-bounds speechRate
  await assertFails(
    prefRef.update({
      speechRate: 5.0,
      updatedAt: pastTime(500),
    })
  );

  // Reject invalid settings doc ID
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("other").set(validSettingsPayload())
  );
});

test("Owner can manage sessions and messages matching Kotlin queries & batch writes; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_1");
  await assertSucceeds(sessionRef.set(validSessionPayload(created)));

  // Mirror Kotlin observeSessions query (orderBy updatedAt desc limit 50)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").orderBy("updatedAt", "desc").limit(50).get()
  );

  // Mirror Kotlin appendMessage create + session update
  const msgRef = sessionRef.collection("messages").doc("msg_1");
  await assertSucceeds(msgRef.set(validMessagePayload(pastTime(2000))));
  await assertSucceeds(
    sessionRef.update({
      lastMessagePreview: "നമസ്കാരം സോനു",
      messageCount: 1,
      updatedAt: pastTime(1000),
    })
  );

  // Mirror Kotlin observeMessages query (orderBy createdAt asc limit 200)
  await assertSucceeds(
    sessionRef.collection("messages").orderBy("createdAt", "asc").limit(200).get()
  );

  // Messages are immutable after creation
  await assertFails(msgRef.update({ content: "Tampered" }));

  // Reject extra @DocumentId `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_bad").set({
      ...validSessionPayload(),
      id: "session_bad",
    })
  );

  // Reject future timestamp
  await assertFails(
    sessionRef.collection("messages").doc("msg_future").set(
      validMessagePayload(new Date(Date.now() + 60000))
    )
  );

  // Cross-user isolation (read, list, create, delete)
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_1").collection("messages").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_1").collection("messages").doc("bob_inject").set(validMessagePayload())
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("session_1").delete()
  );

  // Orphaned message write to non-existent session fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("missing_session").collection("messages").doc("orphan_1").set(validMessagePayload())
  );

  // Owner delete
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(sessionRef.delete());
});

test("Owner can create, list, and delete personal memories; invalid categories and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(memRef.set(validMemoryPayload()));

  // Mirror Kotlin observeMemories query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").orderBy("updatedAt", "desc").limit(100).get()
  );

  // Invalid category fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      ...validMemoryPayload(),
      category: "HACKED_CAT",
    })
  );

  // Cross-user denied (list, get, update, delete, create)
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").update({
      fact: "Poisoned by Bob",
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("bob_mem").set(validMemoryPayload())
  );

  await assertSucceeds(memRef.delete());
});
