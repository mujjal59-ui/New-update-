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

test("Unauthenticated context: denies reads and writes across all user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memoryBackups").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );
});

test("User profile: owner create & partial update succeed; shadow fields, tampered timestamp & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create payload mirroring LxrCloudSyncRepository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Md Ujjal Hossain",
      email: "boss@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update (createdAt preserved, only updated fields changed)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Boss Ujjal",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijack" }));

  // Shadow/unexpected field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc("alice_future_test").set({
      userId: "alice_future_test",
      displayName: "Future",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("MemoryBackups subcollection: owner CRUD & list succeed; invalid category, @DocumentId id field, & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memoryBackups").doc("mem_20261207_1").set({
      userId: ALICE_UID,
      category: "PROJECT_FEATURE",
      title: "v2.55.0 Memory Sync",
      content: "6-category memory & Asia/Dhaka date index synced cleanly.",
      dhakaDate: "2026-12-07",
      monthKey: "2026-12",
      confidence: "VERIFIED",
      versionName: "2.55.0",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memoryBackups").get()
  );

  // Cross-user list/read/write fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memoryBackups").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memoryBackups").doc("mem_bob_inject").set({
      userId: ALICE_UID,
      category: "CONVERSATION",
      title: "Cross-user write",
      content: "Should fail",
      dhakaDate: "2026-12-07",
      monthKey: "2026-12",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId `id` field inside write payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memoryBackups").doc("mem_with_id").set({
      id: "mem_with_id",
      userId: ALICE_UID,
      category: "DATE_EVENT",
      title: "Invalid ID field",
      content: "Must reject",
      dhakaDate: "2026-12-07",
      monthKey: "2026-12",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid category enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memoryBackups").doc("mem_bad_cat").set({
      userId: ALICE_UID,
      category: "UNKNOWN_CATEGORY",
      title: "Bad Category",
      content: "Must reject",
      dhakaDate: "2026-12-07",
      monthKey: "2026-12",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("YouTubeChannels subcollection: owner create/update/list succeed; out-of-range activeAgentsCount & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").doc("yt_main").set({
      userId: ALICE_UID,
      channelId: "UC_LXR_TEST_01",
      channelTitle: "LxR Tech Studio",
      accessMode: "GOOGLE_SIGNIN_AUTHORIZED",
      lastReportSummary: "All 16 agents verified public + owner readiness.",
      activeAgentsCount: 16,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").doc("yt_main").update({
      lastReportSummary: "Updated SEO and outlier velocity digest.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").get()
  );

  // Out-of-range activeAgentsCount (> 16) rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").doc("yt_bad_count").set({
      userId: ALICE_UID,
      channelId: "UC_BAD",
      channelTitle: "Bad",
      accessMode: "PUBLIC_URL_ANALYSIS",
      lastReportSummary: "Invalid",
      activeAgentsCount: 99,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").doc("yt_main").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("youtubeChannels").get());
});
