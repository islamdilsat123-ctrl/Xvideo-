const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_01";
const BOB_UID = "bob_other_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validDevicePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    deviceName: "Pixel 9 Pro",
    model: "Google Pixel 9 Pro",
    androidVersion: "Android 15 (API 35)",
    pairingCode: "482910",
    sessionFingerprint: "A1B2C3D4E5F60718",
    pairingStatus: "PAIRED",
    connectionState: "ONLINE",
    screenSharing: false,
    remoteControlEnabled: false,
    screenCaptureGranted: false,
    accessibilityGranted: false,
    notificationGranted: true,
    batteryBypassGranted: false,
    batteryPercent: 84,
    batteryCharging: true,
    networkType: "Wi-Fi",
    encryptionCipher: "AES-256-GCM / TLS 1.3",
    localDevice: true,
    lastHeartbeatAt: now,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(
    db
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_local")
      .set(validDevicePayload(ALICE_UID))
  );
  await assertFails(db.collection(`users/${ALICE_UID}/access_logs`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/bot_config`).get());
});

test("Owner can register, query, and partially update device; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_local_01")
      .set(validDevicePayload(ALICE_UID))
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/devices`).get());

  await assertSucceeds(
    aliceDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_local_01")
      .update({
        screenSharing: true,
        screenCaptureGranted: true,
        batteryPercent: 83,
        lastHeartbeatAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/devices`).doc("dev_local_01").get()
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(
    bobDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_local_01")
      .update({ screenSharing: true, updatedAt: new Date(Date.now() - 500) })
  );

  // Shadow field & @DocumentId rejection
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_bad_01")
      .set(validDevicePayload(ALICE_UID, { id: "dev_bad_01" }))
  );
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_local_01")
      .update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) })
  );
  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/devices`)
      .doc("dev_bad_ts")
      .set(
        validDevicePayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
          updatedAt: new Date(Date.now() + 60000),
        })
      )
  );
});

test("Commands enforce pending-to-terminal state transitions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const cmdRef = aliceDb.collection(`users/${ALICE_UID}/commands`).doc("cmd_1");

  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      targetDeviceId: "dev_local_01",
      commandType: "STATUS",
      source: "TELEGRAM_BOT",
      status: "PENDING",
      resultMessage: "",
      actorLabel: "chat:123456",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    cmdRef.update({
      status: "EXECUTED",
      resultMessage: "Battery 84%, Wi-Fi, Sharing Off",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal lock prevents mutating EXECUTED command
  await assertFails(
    cmdRef.update({
      status: "PENDING",
      resultMessage: "Reopened",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Access logs are append-only (no updates allowed)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const logRef = aliceDb.collection(`users/${ALICE_UID}/access_logs`).doc("log_1");

  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      deviceId: "dev_local_01",
      eventType: "CONSENT",
      severity: "INFO",
      summary: "Owner granted notification permission",
      actor: "Local Owner",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(logRef.update({ summary: "Tampered log entry" }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/access_logs`).get());
});

test("Telegram bot config enforces doc ID 'telegram' and HTTPS webhook URLs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/bot_config`).doc("telegram").set({
      userId: ALICE_UID,
      botUsername: "xvideo_ctrl_bot",
      authorizedChatId: "987654321",
      webhookUrl: "https://example.com/telegram/webhook",
      pollingEnabled: true,
      tokenConfigured: true,
      lastSyncAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Insecure HTTP webhook URL rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/bot_config`).doc("telegram").update({
      webhookUrl: "http://insecure.example.com/webhook",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Plaintext token field rejected by strict hasOnly schema
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/bot_config`).doc("telegram").update({
      botToken: "123456:SECRET",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Wrong doc ID rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/bot_config`).doc("other").set({
      userId: ALICE_UID,
      botUsername: "bad",
      authorizedChatId: "",
      webhookUrl: "",
      pollingEnabled: false,
      tokenConfigured: false,
      lastSyncAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
});
