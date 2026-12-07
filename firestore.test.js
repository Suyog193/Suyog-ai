const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";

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

// 1. Unauthenticated denial across all collections
test("Unauthenticated users cannot read or write profiles, sessions, messages, or creations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      preferredAspectRatio: "16:9",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("chatSessions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("creations").get()
  );
});

// 2. UserProfile create, partial update, cross-user PII isolation, ghost field rejection
test("Owner can create and update UserProfile; non-owner blocked; ghost fields & future timestamps rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Suyog Creator",
      email: "suyog@example.com",
      preferredAspectRatio: "16:9",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredAspectRatio: "9:16",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user PII read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Top-level users list denied
  await assertFails(aliceDb.collection("users").get());

  // Shadow update (ghost field) rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

// 3. ChatSessions & Messages (including parent exists check & immutability)
test("Owner can manage ChatSessions and immutable ChatMessages; cross-user and orphan writes rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const sessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatSessions")
    .doc("session_1");

  // Orphaned message before session exists must fail
  await assertFails(
    sessionRef.collection("messages").doc("msg_orphan").set({
      userId: ALICE_UID,
      sessionId: "session_1",
      role: "user",
      text: "Orphan message",
      hasImageAttachment: false,
      modelUsed: "",
      createdAt: created,
    })
  );

  // Create session (mirrors Kotlin ChatSession payload, NO "id" field)
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "Cyberpunk Reel Ideas",
      mode: "CHAT",
      modelUsed: "gemini-4-hydrogen",
      messageCount: 0,
      lastMessagePreview: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Query sessions (matches Kotlin Repository .orderBy("updatedAt", DESCENDING))
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Create message under existing session
  const msgRef = sessionRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      sessionId: "session_1",
      role: "user",
      text: "Design a neon Tokyo trailer storyboard.",
      hasImageAttachment: false,
      modelUsed: "",
      createdAt: created,
    })
  );

  // Query messages (matches Kotlin Repository .orderBy("createdAt", ASCENDING))
  await assertSucceeds(
    sessionRef.collection("messages").orderBy("createdAt", "asc").get()
  );

  // Message updates are strictly immutable
  await assertFails(msgRef.update({ text: "Tampered history" }));

  // Partial update on session metadata succeeds
  await assertSucceeds(
    sessionRef.update({
      messageCount: 2,
      lastMessagePreview: "Here is your 4-scene storyboard...",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chatSessions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .doc("session_1")
      .collection("messages")
      .get()
  );
});

// 4. StudioCreations (Images, Videos, Prompts) + Terminal READY lock + ID poisoning
test("Owner can create, list, promote DRAFT->READY, and rename READY creations; tampering rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const creationsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("creations");

  // Empty subcollection list must succeed (proves allow list does not touch existing())
  await assertSucceeds(creationsCol.orderBy("updatedAt", "desc").get());

  // Create VIDEO DRAFT (mirrors Kotlin StudioCreation payload, NO "id" field)
  await assertSucceeds(
    creationsCol.doc("video_draft_1").set({
      userId: ALICE_UID,
      type: "VIDEO",
      title: "Neon Rain Trailer",
      prompt: "A futuristic rain-slicked skyline at midnight with electric cyan reflections.",
      aspectRatio: "16:9",
      stylePreset: "Cinematic Neon",
      status: "DRAFT",
      durationSeconds: 12,
      sceneCount: 3,
      sceneSummaries: [
        "Wide establishing aerial over glowing glass towers",
        "Close-up reflection of neon signage in rain puddles",
        "Dynamic dolly push into an illuminated studio cockpit",
      ],
      modelUsed: "gemini-4-hydrogen",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Promote DRAFT -> READY with localFilePath
  await assertSucceeds(
    creationsCol.doc("video_draft_1").update({
      status: "READY",
      localFilePath: "/data/user/0/app/files/videos/neon_rain.mp4",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Terminal READY creation allows title/localFilePath refresh
  await assertSucceeds(
    creationsCol.doc("video_draft_1").update({
      title: "Neon Rain Final Cut",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal READY creation blocks reverting status to DRAFT or mutating prompt
  await assertFails(
    creationsCol.doc("video_draft_1").update({
      status: "DRAFT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    creationsCol.doc("video_draft_1").update({
      prompt: "Altered prompt after final render",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Extra @DocumentId "id" key must fail on create
  await assertFails(
    creationsCol.doc("bad_id_key").set({
      id: "bad_id_key",
      userId: ALICE_UID,
      type: "IMAGE",
      title: "Bad Payload",
      prompt: "Test",
      aspectRatio: "1:1",
      stylePreset: "Studio",
      status: "READY",
      durationSeconds: 0,
      sceneCount: 0,
      sceneSummaries: [],
      modelUsed: "gemini-nano-banana-2.1",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid document ID characters rejected
  await assertFails(
    creationsCol.doc("bad id with spaces!").set({
      userId: ALICE_UID,
      type: "PROMPT",
      title: "Bad ID",
      prompt: "Test",
      aspectRatio: "1:1",
      stylePreset: "Studio",
      status: "READY",
      durationSeconds: 0,
      sceneCount: 0,
      sceneSummaries: [],
      modelUsed: "gemini-4-hydrogen",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("creations")
      .doc("video_draft_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("creations")
      .doc("video_draft_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(creationsCol.doc("video_draft_1").delete());
});

test("appInstallations allows validated heartbeats and restricts analytics reads strictly to verified owner", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const unverifiedOwnerDb = testEnv.authenticatedContext("owner_unverified", {
    email: "suyogssawant15@gmail.com",
    email_verified: false,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext("owner_uid", {
    email: "suyogssawant15@gmail.com",
    email_verified: true,
  }).firestore();

  const firstSeen = new Date(Date.now() - 10_000);
  const lastActive = new Date(Date.now() - 2_000);

  // Guest device with notifications enabled can register anonymous install heartbeat
  await assertSucceeds(
    unauthDb.collection("appInstallations").doc("inst_guest_001").set({
      deviceId: "inst_guest_001",
      appVersion: "1.3.0",
      platform: "android",
      online: true,
      signedIn: false,
      notificationsEnabled: true,
      firstSeenAt: firstSeen,
      lastActiveAt: firstSeen,
    })
  );

  // Signed-in device can register and update its heartbeat
  await assertSucceeds(
    aliceDb.collection("appInstallations").doc("inst_alice_001").set({
      deviceId: "inst_alice_001",
      appVersion: "1.3.0",
      platform: "android",
      online: true,
      signedIn: true,
      notificationsEnabled: true,
      firstSeenAt: firstSeen,
      lastActiveAt: firstSeen,
    })
  );
  await assertSucceeds(
    aliceDb.collection("appInstallations").doc("inst_alice_001").update({
      online: false,
      notificationsEnabled: true,
      lastActiveAt: lastActive,
    })
  );

  // Cannot mutate immutable firstSeenAt or delete record
  await assertFails(
    aliceDb.collection("appInstallations").doc("inst_alice_001").update({
      firstSeenAt: lastActive,
      lastActiveAt: lastActive,
    })
  );
  await assertFails(
    ownerDb.collection("appInstallations").doc("inst_alice_001").delete()
  );

  // Unauthenticated, regular signed-in users, and unverified owner CANNOT read or list installations
  await assertFails(unauthDb.collection("appInstallations").get());
  await assertFails(unauthDb.collection("appInstallations").doc("inst_guest_001").get());
  await assertFails(aliceDb.collection("appInstallations").get());
  await assertFails(aliceDb.collection("appInstallations").doc("inst_alice_001").get());
  await assertFails(unverifiedOwnerDb.collection("appInstallations").get());

  // Verified owner CAN read & list all installations for live user analytics
  await assertSucceeds(ownerDb.collection("appInstallations").get());
  await assertSucceeds(ownerDb.collection("appInstallations").doc("inst_guest_001").get());
});

test("appConfig/softwareUpdate enforces owner-only publish of live theme, smoothness & feature bundles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext("owner_uid", {
    email: "suyogssawant15@gmail.com",
    email_verified: true,
  }).firestore();

  const updatedAt = new Date(Date.now() - 1000);
  const validRelease = {
    latestVersion: "1.4.0",
    latestVersionCode: 5,
    minimumRequiredVersion: "1.3.0",
    releaseDate: "2026-12-07",
    releaseNotes: "Emerald AMOLED theme + 120Hz smoothness + Unlimited 4K Studio",
    bugFixes: "Keyboard stability & fast failover",
    updateAvailable: true,
    forceUpdate: false,
    notificationsEnabled: true,
    deploymentStatus: "LIVE",
    updateDeploymentUrl: "",
    themePreset: "EMERALD_AMOLED",
    smoothnessPreset: "ULTRA_SMOOTH",
    enableUnlimitedAi: true,
    enableUltra4kMedia: true,
    enablePromptEnhancer: true,
    enableMultiAiChat: true,
    enableHaptics: true,
    previousVersion: "1.3.0",
    previousVersionCode: 4,
    previousMinimumRequiredVersion: "1.2.0",
    previousReleaseNotes: "Previous release",
    previousBugFixes: "",
    publishedByEmail: "suyogssawant15@gmail.com",
    updatedAt,
  };

  // Non-owner cannot publish updates
  await assertFails(
    aliceDb.collection("appConfig").doc("softwareUpdate").set(validRelease)
  );

  // Verified owner CAN publish full live release bundle
  await assertSucceeds(
    ownerDb.collection("appConfig").doc("softwareUpdate").set(validRelease)
  );

  // Invalid themePreset rejected even for owner
  await assertFails(
    ownerDb.collection("appConfig").doc("softwareUpdate").set({
      ...validRelease,
      themePreset: "INVALID_THEME",
    })
  );

  // All users (guest & signed-in) can read /appConfig/softwareUpdate
  await assertSucceeds(unauthDb.collection("appConfig").doc("softwareUpdate").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("softwareUpdate").get());
});
