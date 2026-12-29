const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-no-project";
const DATABASE_ID = "ai-studio-android-sphereca-305852cf-97e5-4dbb-ad93-279bf06c1898";

let testEnv;

before(async () => {
  const rules = fs.readFileSync("firestore.rules", "utf8");
  const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules,
      host,
      port: Number(portStr),
    },
  });
});

after(async () => {
  await testEnv?.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

function ownerDb(uid = "alice_uid") {
  return testEnv.authenticatedContext(uid).firestore(DATABASE_ID);
}

function unauthDb() {
  return testEnv.unauthenticatedContext().firestore(DATABASE_ID);
}

function validUserProfile(userId = "alice_uid", now = new Date(Date.now() - 1000)) {
  return {
    userId,
    displayName: "Alice Streamer",
    email: "alice@example.com",
    creatorName: "Call 360 Creator",
    creatorBio: "Independent 360° creator.",
    showSplashOnLaunch: true,
    preferredResolution: "4K",
    preferredFps: 60,
    preferredCodec: "HEVC",
    viewportTilingEnabled: true,
    fallbackCodecEnabled: true,
    relayServerUrl: "",
    relayRoomCode: "",
    createdAt: now,
    updatedAt: now,
  };
}

function validCameraProfile(userId = "alice_uid", now = new Date(Date.now() - 1000)) {
  return {
    userId,
    name: "Studio Ricoh Theta",
    brand: "RICOH_THETA",
    host: "192.168.1.42",
    port: 80,
    streamPath: "/osc/commands/execute",
    connectionMode: "WLAN_CLIENT",
    defaultCamera: true,
    lastFirmware: "3.10.1",
    batteryPercent: 88,
    lastConnectedMs: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
  };
}

function validCallRecord(userId = "alice_uid", now = new Date(Date.now() - 1000)) {
  return {
    userId,
    contactName: "Alex Rivera",
    phoneNumber: "+1 (415) 555-0194",
    callType: "OUTGOING_360",
    durationSec: 120,
    timestampMs: Date.now() - 5000,
    cameraLabel: "Studio Ricoh Theta",
    resolutionLabel: "4K • 60fps • HEVC",
    encrypted: true,
    note: "Encrypted 360° session",
    fileSizeBytes: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validSupportLink(userId = "alice_uid", now = new Date(Date.now() - 1000)) {
  return {
    userId,
    label: "Buy Me a Coffee",
    handle: "@call360",
    url: "https://buymeacoffee.com/call360",
    platform: "BUY_ME_A_COFFEE",
    enabled: true,
    sortOrder: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("unauthenticated access is denied everywhere", async () => {
  const db = unauthDb();
  await assertFails(db.collection("users").doc("alice_uid").get());
  await assertFails(db.collection("users").doc("alice_uid").set(validUserProfile()));
  await assertFails(db.collection("users").doc("alice_uid").collection("cameras").doc("cam_1").get());
  await assertFails(db.collection("users").doc("alice_uid").collection("cameras").get());
  await assertFails(db.collection("unknown").doc("doc1").get());
});

test("owner can create, read, and update user profile while preserving createdAt", async () => {
  const db = ownerDb("alice_uid");
  const ref = db.collection("users").doc("alice_uid");
  const createdAt = new Date(Date.now() - 60000);
  const profile = validUserProfile("alice_uid", createdAt);
  await assertSucceeds(ref.set(profile));
  await assertSucceeds(ref.get());

  // Valid update keeping createdAt and userId immutable
  await assertSucceeds(
    ref.update({
      preferredResolution: "8K",
      preferredCodec: "AV1",
      updatedAt: new Date(Date.now() - 1000),
    }),
  );

  // Listing /users is disallowed
  await assertFails(db.collection("users").get());

  // Modifying createdAt or userId must fail
  await assertFails(ref.update({ createdAt: new Date(Date.now() - 5000) }));
  await assertFails(ref.update({ userId: "bob_uid" }));
});

test("cross-user read/write isolation is strictly enforced", async () => {
  const aliceDb = ownerDb("alice_uid");
  const bobDb = ownerDb("bob_uid");

  await assertSucceeds(aliceDb.collection("users").doc("alice_uid").set(validUserProfile("alice_uid")));
  await assertSucceeds(
    aliceDb.collection("users").doc("alice_uid").collection("cameras").doc("cam_1").set(validCameraProfile("alice_uid")),
  );

  await assertFails(bobDb.collection("users").doc("alice_uid").get());
  await assertFails(bobDb.collection("users").doc("alice_uid").collection("cameras").doc("cam_1").get());
  await assertFails(bobDb.collection("users").doc("alice_uid").collection("cameras").get());
  await assertFails(
    bobDb.collection("users").doc("alice_uid").collection("cameras").doc("cam_2").set(validCameraProfile("bob_uid")),
  );
  await assertFails(bobDb.collection("users").doc("alice_uid").collection("cameras").doc("cam_1").delete());
});

test("cameras subcollection validates schema, enums, bounds, extra fields, and future timestamps", async () => {
  const db = ownerDb("alice_uid");
  const col = db.collection("users").doc("alice_uid").collection("cameras");

  // Valid create + list query
  await assertSucceeds(col.doc("cam_1").set(validCameraProfile("alice_uid")));
  await assertSucceeds(col.orderBy("lastConnectedMs", "desc").get());

  // Valid optional batteryPercent omitted
  const noBattery = validCameraProfile("alice_uid");
  delete noBattery.batteryPercent;
  await assertSucceeds(col.doc("cam_2").set(noBattery));

  // Extra ghost field rejected
  await assertFails(col.doc("cam_extra").set({ ...validCameraProfile("alice_uid"), hacker: true }));

  // Invalid port rejected
  await assertFails(col.doc("cam_port").set({ ...validCameraProfile("alice_uid"), port: 99999 }));

  // Invalid brand enum rejected
  await assertFails(col.doc("cam_brand").set({ ...validCameraProfile("alice_uid"), brand: "UNKNOWN" }));

  // Future timestamp rejected
  const future = new Date(Date.now() + 60 * 60 * 1000);
  await assertFails(col.doc("cam_future").set(validCameraProfile("alice_uid", future)));

  // Oversized name rejected
  await assertFails(col.doc("cam_big").set({ ...validCameraProfile("alice_uid"), name: "a".repeat(101) }));
});

test("callRecords and supportLinks validate and allow owner CRUD", async () => {
  const db = ownerDb("alice_uid");
  const records = db.collection("users").doc("alice_uid").collection("callRecords");
  const links = db.collection("users").doc("alice_uid").collection("supportLinks");

  await assertSucceeds(records.doc("rec_1").set(validCallRecord("alice_uid")));
  await assertSucceeds(records.orderBy("timestampMs", "desc").get());
  await assertFails(records.doc("rec_bad").set({ ...validCallRecord("alice_uid"), callType: "HACKED" }));
  await assertFails(records.doc("rec_neg").set({ ...validCallRecord("alice_uid"), durationSec: -5 }));
  await assertSucceeds(records.doc("rec_1").delete());

  await assertSucceeds(links.doc("lnk_1").set(validSupportLink("alice_uid")));
  await assertSucceeds(links.orderBy("sortOrder", "asc").get());
  await assertFails(links.doc("lnk_bad").set({ ...validSupportLink("alice_uid"), platform: "CRYPTO" }));
  await assertSucceeds(links.doc("lnk_1").delete());

  // Catch-all deny
  await assertFails(db.collection("users").doc("alice_uid").collection("secret").doc("x").set({ a: 1 }));
});
