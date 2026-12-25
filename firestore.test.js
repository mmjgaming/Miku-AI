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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles, projects, or artifacts", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      title: "Blocked",
      description: "",
      customInstructions: "",
      installedSkillIds: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(db.collection("users").doc(ALICE_UID).collection("artifacts").get());
});

test("Owner can create, update, read, and delete profile with valid schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      bestGameScore: 120,
      preferredLanguage: "EN",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bestGameScore: 240,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bestGameScore: 300,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user cannot read or modify Alice's profile
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Bob" }));
});

test("Owner can sync and list projects; cross-user and malformed writes are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_demo_1").set({
      userId: ALICE_UID,
      title: "Miku Video Studio",
      description: "Multi-file Python scene setup",
      customInstructions: "Use modular character.py and background.py.",
      installedSkillIds: ["skill_video_1"],
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_demo_1").update({
      title: "Miku Pro Video Studio",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId "id" stored inside document fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_demo_2").set({
      id: "proj_demo_2",
      userId: ALICE_UID,
      title: "Bad ID Field",
      description: "",
      customInstructions: "",
      installedSkillIds: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject cross-user access
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_demo_1").delete()
  );
});

test("Owner can sync and list artifacts; invalid kind enum is rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("artifacts").doc("art_1").set({
      userId: ALICE_UID,
      title: "Intro Film",
      kind: "VIDEO",
      language: "python",
      previewSummary: "Multi-file HD animation script",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("artifacts").get()
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("artifacts").doc("art_bad").set({
      userId: ALICE_UID,
      title: "Invalid Kind",
      kind: "EXECUTABLE",
      language: "bin",
      previewSummary: "",
      createdAt: past,
      updatedAt: past,
    })
  );
});
