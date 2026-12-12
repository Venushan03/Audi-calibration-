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

function validPresetPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 10000);
  return {
    userId: uid,
    name: "SQ Harman Stage",
    genre: "SQ Competition",
    vehicleName: "Sedan 4.1",
    targetCurve: "HARMAN_CAR",
    masterGainDb: -1.5,
    speakerCount: 5,
    subwooferEnabled: true,
    active: true,
    eqGains: [2.0, 1.5, -2.5, 0.0, 0.5, 0.0, 1.0, 1.5, 1.0, 0.5],
    eqFreqs: [31.5, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000],
    eqQs: [0.9, 1.4, 2.2, 1.4, 1.4, 1.4, 1.4, 1.4, 1.4, 0.9],
    timeAlignmentMs: { FRONT_LEFT: 2.41, FRONT_RIGHT: 1.42, SUBWOOFER: 0.0 },
    crossover: { frontHpfHz: 80.0, rearHpfHz: 90.0, subLpfHz: 80.0 },
    multiband: { subThreshDb: -14.0, subRatio: 3.2, limiterCeilingDb: -0.3 },
    saturation: { enabled: true, mode: "TAPE_WARMTH", drivePercent: 24.0 },
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validMeasurementPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 10000);
  return {
    userId: uid,
    title: "Cabin Sweep #1",
    connectionType: "BLUETOOTH_A2DP",
    deviceName: "Alpine iLX-F509",
    detectedSpeakers: 5,
    subwooferDetected: true,
    noiseFloorDb: -54.2,
    peakResonanceHz: 125.0,
    thdPercent: 0.42,
    spectrumDb: [64, 68, 73, 77, 79, 75, 72, 76, 81, 74],
    createdAt: past,
    updatedAt: past,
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

test("Unauthenticated user cannot read or write presets or measurements", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("presets").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("presets").doc("p1").set(validPresetPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("measurements").doc("m1").set(validMeasurementPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, partial update, and delete presets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("presets").doc("preset_1");

  await assertSucceeds(ref.set(validPresetPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("presets").get());
  await assertSucceeds(ref.update({ active: false, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(ref.delete());
});

test("Rejects @DocumentId 'id' ghost field, spoofed userId, future timestamp, and immutable createdAt change", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const presets = aliceDb.collection("users").doc(ALICE_UID).collection("presets");

  await assertFails(presets.doc("p_id").set(validPresetPayload(ALICE_UID, { id: "p_id" })));
  await assertFails(presets.doc("p_spoof").set(validPresetPayload(BOB_UID)));
  await assertFails(presets.doc("p_future").set(validPresetPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })));

  await assertSucceeds(presets.doc("p_ok").set(validPresetPayload(ALICE_UID)));
  await assertFails(presets.doc("p_ok").update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) }));
});

test("Cross-user isolation blocks Bob from reading or modifying Alice presets & measurements", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("presets").doc("p_alice").set(validPresetPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("measurements").doc("m_alice").set(validMeasurementPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("presets").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("presets").doc("p_alice").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("presets").doc("p_alice").update({ active: false }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("measurements").doc("m_alice").get());
});

test("Measurement create and AI summary partial update succeed for owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("measurements").doc("meas_1");
  await assertSucceeds(ref.set(validMeasurementPayload(ALICE_UID)));
  await assertSucceeds(ref.update({ aiSummary: "Cut 125Hz by -3.5dB Q=2.4", updatedAt: new Date(Date.now() - 1000) }));
});
