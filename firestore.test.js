const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_admin_1";
const BOB_UID = "bob_member_2";
const EVE_UID = "eve_outsider_3";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("families").doc("fam_1").get());
  await assertFails(unauth.collection("devices").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("securityEvents").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("remoteAlarms").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("cameraRequests").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile: owner-only PII isolation and immutable fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      activeFamilyId: "",
      pinEnabled: false,
      biometricEnabled: false,
      twoFactorEnabled: false,
      recoveryConfigured: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pinEnabled: true,
      biometricEnabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Family creation, invite code lookup, pending approval, and privacy controls", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Create family + invite code + admin member doc
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").set({
      name: "Vance Household",
      adminUid: ALICE_UID,
      inviteCode: "AG7K9P",
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("inviteCodes").doc("AG7K9P").set({
      familyId: "fam_1",
      familyName: "Vance Household",
      adminUid: ALICE_UID,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").collection("members").doc(ALICE_UID).set({
      uid: ALICE_UID,
      familyId: "fam_1",
      adminUid: ALICE_UID,
      memberUids: [ALICE_UID],
      displayName: "Alice",
      email: "alice@example.com",
      role: "admin",
      status: "approved",
      inviteCode: "AG7K9P",
      locationSharingMode: "live",
      tempSharingUntilMs: 0,
      locationHistoryConsent: true,
      cameraConsent: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Listing inviteCodes is blocked (no scraping)
  await assertFails(bobDb.collection("inviteCodes").get());

  // Point-lookup by exact code succeeds
  await assertSucceeds(bobDb.collection("inviteCodes").doc("AG7K9P").get());

  // Bob cannot self-approve or claim admin role
  await assertFails(
    bobDb.collection("families").doc("fam_1").collection("members").doc(BOB_UID).set({
      uid: BOB_UID,
      familyId: "fam_1",
      adminUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      displayName: "Bob",
      email: "bob@example.com",
      role: "member",
      status: "approved",
      inviteCode: "AG7K9P",
      locationSharingMode: "off",
      tempSharingUntilMs: 0,
      locationHistoryConsent: false,
      cameraConsent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob requests to join as pending member
  await assertSucceeds(
    bobDb.collection("families").doc("fam_1").collection("members").doc(BOB_UID).set({
      uid: BOB_UID,
      familyId: "fam_1",
      adminUid: ALICE_UID,
      memberUids: [ALICE_UID],
      displayName: "Bob",
      email: "bob@example.com",
      role: "member",
      status: "pending",
      inviteCode: "AG7K9P",
      locationSharingMode: "off",
      tempSharingUntilMs: 0,
      locationHistoryConsent: false,
      cameraConsent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin queries members
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").collection("members").where("adminUid", "==", ALICE_UID).get()
  );

  // Admin approves Bob
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").collection("members").doc(BOB_UID).update({
      status: "approved",
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob updates own privacy settings
  await assertSucceeds(
    bobDb.collection("families").doc("fam_1").collection("members").doc(BOB_UID).update({
      locationSharingMode: "temporary",
      tempSharingUntilMs: Date.now() + 3600000,
      cameraConsent: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Eve (outsider) cannot read family, members, or run unfiltered list
  await assertFails(eveDb.collection("families").doc("fam_1").get());
  await assertFails(eveDb.collection("families").doc("fam_1").collection("members").doc(ALICE_UID).get());
  await assertFails(eveDb.collection("families").doc("fam_1").collection("members").get());
  const eveMembersSnap = await assertSucceeds(
    eveDb.collection("families").doc("fam_1").collection("members").where("memberUids", "array-contains", EVE_UID).get()
  );
  if (eveMembersSnap.size !== 0) {
    throw new Error("Eve should see 0 members");
  }
});

test("Devices, location history consent, security events, remote alarms, and camera requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await aliceDb.collection("families").doc("fam_1").set({
    name: "Vance Household",
    adminUid: ALICE_UID,
    inviteCode: "AG7K9P",
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });

  await aliceDb.collection("families").doc("fam_1").update({
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: new Date(Date.now() - 2000),
  });

  // Alice registers device (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("devices").doc("dev_alice").set({
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      familyId: "fam_1",
      memberUids: [ALICE_UID, BOB_UID],
      deviceName: "Pixel 9 Pro",
      osVersion: "Android 16",
      online: true,
      batteryLevel: 88,
      charging: false,
      sharingMode: "live",
      tempSharingUntilMs: 0,
      latitude: 37.7749,
      longitude: -122.4194,
      locationLabel: "San Francisco",
      locationHistoryConsent: true,
      cameraConsent: true,
      intruderTrapArmed: true,
      revoked: false,
      lastHeartbeatMs: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered family query succeeds; unfiltered query and outsider doc read fail
  await assertSucceeds(
    bobDb.collection("devices").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("devices").get());
  await assertFails(eveDb.collection("devices").doc("dev_alice").get());
  const eveDevicesSnap = await assertSucceeds(
    eveDb.collection("devices").where("memberUids", "array-contains", EVE_UID).get()
  );
  if (eveDevicesSnap.size !== 0) {
    throw new Error("Eve should see 0 devices");
  }

  // Location history requires consentGranted == true
  await assertSucceeds(
    aliceDb.collection("devices").doc("dev_alice").collection("locationHistory").doc("pt_1").set({
      ownerUid: ALICE_UID,
      familyId: "fam_1",
      memberUids: [ALICE_UID, BOB_UID],
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 12.0,
      consentGranted: true,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb
      .collection("devices")
      .doc("dev_alice")
      .collection("locationHistory")
      .where("memberUids", "array-contains", BOB_UID)
      .where("consentGranted", "==", true)
      .get()
  );

  // Bob triggers remote alarm on Alice's device
  await assertSucceeds(
    bobDb.collection("remoteAlarms").doc("alm_1").set({
      familyId: "fam_1",
      memberUids: [ALICE_UID, BOB_UID],
      targetDeviceId: "dev_alice",
      targetDeviceName: "Pixel 9 Pro",
      targetOwnerUid: ALICE_UID,
      triggeredByUid: BOB_UID,
      triggeredByName: "Bob",
      triggeredByDeviceName: "Galaxy S25",
      message: "Find my phone!",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice marks ringing, then stopped
  await assertSucceeds(
    aliceDb.collection("remoteAlarms").doc("alm_1").update({
      status: "ringing",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("remoteAlarms").doc("alm_1").update({
      status: "stopped",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: cannot reopen stopped alarm
  await assertFails(
    aliceDb.collection("remoteAlarms").doc("alm_1").update({
      status: "ringing",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Bob requests remote camera check; Alice approves & captures
  await assertSucceeds(
    bobDb.collection("cameraRequests").doc("cam_1").set({
      familyId: "fam_1",
      memberUids: [ALICE_UID, BOB_UID],
      requesterUid: BOB_UID,
      requesterName: "Bob",
      requesterDeviceName: "Galaxy S25",
      targetDeviceId: "dev_alice",
      targetDeviceName: "Pixel 9 Pro",
      targetOwnerUid: ALICE_UID,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Requester cannot self-approve camera request
  await assertFails(
    bobDb.collection("cameraRequests").doc("cam_1").update({
      status: "approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Target owner approves & captures
  await assertSucceeds(
    aliceDb.collection("cameraRequests").doc("cam_1").update({
      status: "captured",
      photoBase64: "dGVzdA==",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Target owner can end session
  await assertSucceeds(
    aliceDb.collection("cameraRequests").doc("cam_1").update({
      status: "ended",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Wrong PIN security event
  await assertSucceeds(
    aliceDb.collection("securityEvents").doc("evt_1").set({
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      familyId: "fam_1",
      memberUids: [ALICE_UID, BOB_UID],
      deviceId: "dev_alice",
      deviceName: "Pixel 9 Pro",
      eventType: "wrong_pin",
      severity: "critical",
      title: "3 Failed Vault PIN Attempts",
      description: "Front-camera verification captured with alert.",
      latitude: 37.7749,
      longitude: -122.4194,
      acknowledged: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("securityEvents").where("memberUids", "array-contains", BOB_UID).get()
  );
});
