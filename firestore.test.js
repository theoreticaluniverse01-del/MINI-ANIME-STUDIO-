const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_studio_1";
const BOB_UID = "bob_studio_2";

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

function projectPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    name: "Cyber Ronin Episode 1",
    description: "Rooftop duel sequence",
    fps: 24,
    totalFrames: 48,
    aspectRatio: "16:9",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write studio projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(projectPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, update, list, and delete project; ghost fields & bad types fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(projRef.set(projectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Partial update preserving createdAt
  await assertSucceeds(
    projRef.update({
      name: "Cyber Ronin — Cut 02",
      fps: 12,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid fps (not in [12, 24, 30])
  await assertFails(
    projRef.update({
      fps: 60,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    projRef.update({
      createdAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject ghost field / @DocumentId id field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_ghost").set({
      ...projectPayload(ALICE_UID),
      id: "proj_ghost",
    })
  );

  await assertSucceeds(projRef.delete());
});

test("Cross-user isolation: Bob cannot read or mutate Alice's project or subcollections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").set(projectPayload(ALICE_UID))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_alice").collection("scenes").doc("s1").set({
      userId: BOB_UID,
      projectId: "proj_alice",
      orderIndex: 0,
      title: "Hijack Scene",
      description: "",
      scriptText: "",
      cameraPreset: "Wide Establishing",
      lightingMood: "Neon",
      durationFrames: 48,
      aiPlanSummary: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Subcollections (characters, scenes, shots, keyframes) enforce parent project existence and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1500);
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  // Orphaned character write before project exists must fail
  await assertFails(
    projRef.collection("characters").doc("char_orphan").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Kaito",
      role: "Protagonist",
      notes: "Dual katana",
      localImagePath: "",
      thumbnailBase64: "",
      paletteHexes: ["#00E5A0"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create parent project first
  await assertSucceeds(projRef.set(projectPayload(ALICE_UID)));

  // Character create & update
  await assertSucceeds(
    projRef.collection("characters").doc("char_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Kaito",
      role: "Protagonist",
      notes: "Dual katana",
      localImagePath: "",
      thumbnailBase64: "",
      paletteHexes: ["#00E5A0", "#38BDF8"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scene create & update
  await assertSucceeds(
    projRef.collection("scenes").doc("scene_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      orderIndex: 0,
      title: "Rainy Rooftop Confrontation",
      description: "Lightning illuminates the skyline",
      scriptText: "[ANTIC] Hero crouches; [SQUASH] lands heavy",
      cameraPreset: "Dynamic Low Angle",
      lightingMood: "Neon Cyberpunk Rain",
      durationFrames: 48,
      aiPlanSummary: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Shot create
  await assertSucceeds(
    projRef.collection("shots").doc("shot_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      sceneId: "scene_1",
      shotNumber: 1,
      title: "Low-angle anticipation crouch",
      actionNote: "Deep knee bend before dash",
      cameraMove: "Slow Push-In",
      principle: "Anticipation",
      startFrame: 1,
      durationFrames: 16,
      characterName: "Kaito",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Keyframe create & reject invalid principle
  await assertSucceeds(
    projRef.collection("keyframes").doc("kf_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      frame: 1,
      layerId: "lyr_body",
      beatType: "key",
      principle: "Anticipation",
      actionNote: "Crouch coil",
      viewAngle: "3_4",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    projRef.collection("keyframes").doc("kf_bad").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      frame: 2,
      layerId: "lyr_body",
      beatType: "key",
      principle: "InvalidPrinciple",
      actionNote: "Bad",
      viewAngle: "3_4",
      createdAt: now,
      updatedAt: now,
    })
  );

  // List queries succeed on owner's subcollections
  await assertSucceeds(projRef.collection("characters").get());
  await assertSucceeds(projRef.collection("scenes").get());
  await assertSucceeds(projRef.collection("shots").get());
  await assertSucceeds(projRef.collection("keyframes").get());
});
