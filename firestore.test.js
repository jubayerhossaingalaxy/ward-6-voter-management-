const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_super_1";
const OWNER_EMAIL = "jubayerhossaingalaxy@gmail.com";
const SECOND_SUPER_UID = "super_2";
const SECOND_SUPER_EMAIL = "super2@ward6.example";
const ADMIN_UID = "admin_1";
const ADMIN_EMAIL = "admin@ward6.example";
const MANAGER_UID = "manager_1";
const MANAGER_EMAIL = "manager@ward6.example";
const DATA_ENTRY_UID = "data_entry_1";
const DATA_ENTRY_EMAIL = "entry@ward6.example";
const VIEWER_UID = "viewer_1";
const VIEWER_EMAIL = "viewer@ward6.example";
const SUSPENDED_UID = "suspended_1";
const SUSPENDED_EMAIL = "suspended@ward6.example";
const REVOKED_UID = "revoked_1";
const REVOKED_EMAIL = "revoked@ward6.example";
const INVITE_HASH = "a".repeat(64);
const INVITE_HASH_2 = "b".repeat(64);
const INVITE_HASH_EXPIRED = "c".repeat(64);
const INVITE_HASH_SUPER = "d".repeat(64);
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeUser(uid, displayName, email, role, status, past, version = 1) {
  return {
    uid,
    displayName,
    email,
    role,
    status,
    permissionVersion: version,
    createdAt: past,
    updatedAt: past,
  };
}

async function seedStandardUsers(past) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER_UID).set(makeUser(OWNER_UID, "Owner", OWNER_EMAIL, "SUPER_ADMIN", "ACTIVE", past));
    await db.collection("users").doc(SECOND_SUPER_UID).set(makeUser(SECOND_SUPER_UID, "Super2", SECOND_SUPER_EMAIL, "SUPER_ADMIN", "ACTIVE", past));
    await db.collection("users").doc(ADMIN_UID).set(makeUser(ADMIN_UID, "Admin", ADMIN_EMAIL, "ADMIN", "ACTIVE", past));
    await db.collection("users").doc(MANAGER_UID).set(makeUser(MANAGER_UID, "Manager", MANAGER_EMAIL, "MANAGER", "ACTIVE", past));
    await db.collection("users").doc(DATA_ENTRY_UID).set(makeUser(DATA_ENTRY_UID, "DataEntry", DATA_ENTRY_EMAIL, "DATA_ENTRY", "ACTIVE", past));
    await db.collection("users").doc(VIEWER_UID).set(makeUser(VIEWER_UID, "Viewer", VIEWER_EMAIL, "VIEWER", "ACTIVE", past));
    await db.collection("users").doc(SUSPENDED_UID).set(makeUser(SUSPENDED_UID, "Suspended", SUSPENDED_EMAIL, "ADMIN", "SUSPENDED", past));
    await db.collection("users").doc(REVOKED_UID).set(makeUser(REVOKED_UID, "Revoked", REVOKED_EMAIL, "ADMIN", "REVOKED", past));
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("01. Unauthenticated access is denied on all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(OWNER_UID).get());
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("invitations").doc(INVITE_HASH).get());
  await assertFails(db.collection("registrationRequests").doc(VIEWER_UID).get());
  await assertFails(db.collection("auditLogs").get());
  await assertFails(db.collection("voterRecords").doc("x").get());
});

test("02. Unverified account cannot bootstrap owner or redeem invitations", async () => {
  const past = new Date(Date.now() - 3000);
  const future = new Date(Date.now() + 86400000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("invitations").doc(INVITE_HASH).set({
      codeHash: INVITE_HASH,
      invitedEmail: VIEWER_EMAIL,
      assignedRole: "VIEWER",
      createdBy: OWNER_UID,
      status: "OPEN",
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    });
  });

  const spoofOwner = testEnv.authenticatedContext("spoof_uid", {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofOwner.collection("users").doc("spoof_uid").set(
    makeUser("spoof_uid", "Spoofer", OWNER_EMAIL, "SUPER_ADMIN", "ACTIVE", past)
  ));

  const unverifiedViewer = testEnv.authenticatedContext(VIEWER_UID, {
    email: VIEWER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedViewer.collection("invitations").doc(INVITE_HASH).get());
  await assertFails(unverifiedViewer.collection("invitations").doc(INVITE_HASH).update({
    status: "REDEEMED",
    redeemedBy: VIEWER_UID,
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("03. Authorized owner bootstrap succeeds and cross-user reads stay blocked", async () => {
  const past = new Date(Date.now() - 5000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).set(
    makeUser(OWNER_UID, "Md Shakil", OWNER_EMAIL, "SUPER_ADMIN", "ACTIVE", past)
  ));

  const viewerDb = testEnv.authenticatedContext(VIEWER_UID, {
    email: VIEWER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(viewerDb.collection("users").doc(OWNER_UID).get());
  await assertFails(viewerDb.collection("users").get());
  await assertSucceeds(viewerDb.collection("users").where("uid", "==", VIEWER_UID).get());
});

test("04. Normal users cannot change own role, activate own account, or inject extra fields", async () => {
  const past = new Date(Date.now() - 5000);
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID, {
    email: VIEWER_EMAIL,
    email_verified: true,
  }).firestore();

  // Direct ACTIVE creation denied
  await assertFails(viewerDb.collection("users").doc(VIEWER_UID).set(
    makeUser(VIEWER_UID, "Viewer", VIEWER_EMAIL, "VIEWER", "ACTIVE", past)
  ));

  // Direct ADMIN creation denied
  await assertFails(viewerDb.collection("users").doc(VIEWER_UID).set(
    makeUser(VIEWER_UID, "Viewer", VIEWER_EMAIL, "ADMIN", "PENDING", past)
  ));

  // Valid PENDING VIEWER creation succeeds
  await assertSucceeds(viewerDb.collection("users").doc(VIEWER_UID).set(
    makeUser(VIEWER_UID, "Viewer", VIEWER_EMAIL, "VIEWER", "PENDING", past)
  ));

  // Self displayName update allowed
  await assertSucceeds(viewerDb.collection("users").doc(VIEWER_UID).update({
    displayName: "Updated Viewer",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Self role escalation, self activation, and unexpected field denied
  await assertFails(viewerDb.collection("users").doc(VIEWER_UID).update({
    role: "SUPER_ADMIN",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(viewerDb.collection("users").doc(VIEWER_UID).update({
    status: "ACTIVE",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(viewerDb.collection("users").doc(VIEWER_UID).update({
    displayName: "Hack",
    extraField: "injected",
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("05. VIEWER, DATA_ENTRY, and MANAGER cannot perform admin writes or role assignments", async () => {
  const past = new Date(Date.now() - 10000);
  await seedStandardUsers(past);

  for (const [uid, email] of [
    [VIEWER_UID, VIEWER_EMAIL],
    [DATA_ENTRY_UID, DATA_ENTRY_EMAIL],
    [MANAGER_UID, MANAGER_EMAIL],
  ]) {
    const db = testEnv.authenticatedContext(uid, { email, email_verified: true }).firestore();
    await assertFails(db.collection("users").get());
    await assertFails(db.collection("auditLogs").get());
    await assertFails(db.collection("users").doc(VIEWER_UID).update({
      role: "ADMIN",
      permissionVersion: 2,
      updatedAt: new Date(Date.now() - 1000),
    }));
    await assertFails(db.collection("invitations").doc(INVITE_HASH).set({
      codeHash: INVITE_HASH,
      invitedEmail: "x@ward6.example",
      assignedRole: "VIEWER",
      createdBy: uid,
      status: "OPEN",
      expiresAt: new Date(Date.now() + 86400000),
      createdAt: past,
      updatedAt: past,
    }));
  }
});

test("06. ADMIN can manage lower roles with monotonic permissionVersion, cannot touch SUPER_ADMIN or owner", async () => {
  const past = new Date(Date.now() - 10000);
  await seedStandardUsers(past);

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Allowed: promote VIEWER -> MANAGER with incremented permissionVersion
  await assertSucceeds(adminDb.collection("users").doc(VIEWER_UID).update({
    role: "MANAGER",
    status: "ACTIVE",
    approvedBy: ADMIN_UID,
    approvedAt: new Date(Date.now() - 1000),
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Denied: permissionVersion rollback / non-increment on role change
  await assertFails(adminDb.collection("users").doc(VIEWER_UID).update({
    role: "DATA_ENTRY",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Denied: assign SUPER_ADMIN
  await assertFails(adminDb.collection("users").doc(VIEWER_UID).update({
    role: "SUPER_ADMIN",
    permissionVersion: 3,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Denied: modify own role
  await assertFails(adminDb.collection("users").doc(ADMIN_UID).update({
    role: "SUPER_ADMIN",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Denied: modify bootstrap owner or second SUPER_ADMIN
  await assertFails(adminDb.collection("users").doc(OWNER_UID).update({
    status: "SUSPENDED",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(adminDb.collection("users").doc(SECOND_SUPER_UID).update({
    status: "SUSPENDED",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Denied: ADMIN deleting users
  await assertFails(adminDb.collection("users").doc(VIEWER_UID).delete());
});

test("07. Bootstrap owner is protected against modification and deletion by another SUPER_ADMIN", async () => {
  const past = new Date(Date.now() - 10000);
  await seedStandardUsers(past);

  const secondSuperDb = testEnv.authenticatedContext(SECOND_SUPER_UID, {
    email: SECOND_SUPER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertFails(secondSuperDb.collection("users").doc(OWNER_UID).update({
    status: "SUSPENDED",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(secondSuperDb.collection("users").doc(OWNER_UID).delete());

  // Owner CAN manage second SUPER_ADMIN
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(ownerDb.collection("users").doc(SECOND_SUPER_UID).update({
    status: "SUSPENDED",
    permissionVersion: 2,
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("08. Suspended and Revoked accounts cannot perform protected admin operations", async () => {
  const past = new Date(Date.now() - 10000);
  await seedStandardUsers(past);

  for (const [uid, email] of [
    [SUSPENDED_UID, SUSPENDED_EMAIL],
    [REVOKED_UID, REVOKED_EMAIL],
  ]) {
    const db = testEnv.authenticatedContext(uid, { email, email_verified: true }).firestore();
    await assertFails(db.collection("users").get());
    await assertFails(db.collection("auditLogs").get());
    await assertFails(db.collection("users").doc(VIEWER_UID).update({
      role: "MANAGER",
      permissionVersion: 2,
      updatedAt: new Date(Date.now() - 500),
    }));
  }
});

test("09. Invitations reject pre-expired create, wrong email, replay, and SUPER_ADMIN redemption forgery", async () => {
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 86400000);
  await seedStandardUsers(past);

  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID, {
    email: VIEWER_EMAIL,
    email_verified: true,
  }).firestore();
  const otherDb = testEnv.authenticatedContext("other_1", {
    email: "other@ward6.example",
    email_verified: true,
  }).firestore();

  // Pre-expired invite creation fails
  await assertFails(ownerDb.collection("invitations").doc(INVITE_HASH_EXPIRED).set({
    codeHash: INVITE_HASH_EXPIRED,
    invitedEmail: VIEWER_EMAIL,
    assignedRole: "VIEWER",
    createdBy: OWNER_UID,
    status: "OPEN",
    expiresAt: new Date(Date.now() - 1000),
    createdAt: past,
    updatedAt: past,
  }));

  // ADMIN cannot create SUPER_ADMIN invite
  await assertFails(adminDb.collection("invitations").doc(INVITE_HASH_SUPER).set({
    codeHash: INVITE_HASH_SUPER,
    invitedEmail: VIEWER_EMAIL,
    assignedRole: "SUPER_ADMIN",
    createdBy: ADMIN_UID,
    status: "OPEN",
    expiresAt: future,
    createdAt: past,
    updatedAt: past,
  }));

  // Owner creates SUPER_ADMIN invite -> ADMIN cannot revoke it
  await assertSucceeds(ownerDb.collection("invitations").doc(INVITE_HASH_SUPER).set({
    codeHash: INVITE_HASH_SUPER,
    invitedEmail: VIEWER_EMAIL,
    assignedRole: "SUPER_ADMIN",
    createdBy: OWNER_UID,
    status: "OPEN",
    expiresAt: future,
    createdAt: past,
    updatedAt: past,
  }));
  await assertFails(adminDb.collection("invitations").doc(INVITE_HASH_SUPER).update({
    status: "REVOKED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Valid DATA_ENTRY invitation
  await assertSucceeds(ownerDb.collection("invitations").doc(INVITE_HASH).set({
    codeHash: INVITE_HASH,
    invitedEmail: VIEWER_EMAIL,
    assignedRole: "DATA_ENTRY",
    createdBy: OWNER_UID,
    status: "OPEN",
    expiresAt: future,
    createdAt: past,
    updatedAt: past,
  }));

  // Wrong email cannot redeem
  await assertFails(otherDb.collection("invitations").doc(INVITE_HASH).update({
    status: "REDEEMED",
    redeemedBy: "other_1",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Forged registration request WITHOUT redeeming invite in same batch fails
  await assertFails(viewerDb.collection("registrationRequests").doc(VIEWER_UID).set({
    uid: VIEWER_UID,
    email: VIEWER_EMAIL,
    displayName: "Forged",
    invitationHash: INVITE_HASH,
    requestedRole: "SUPER_ADMIN",
    status: "PENDING",
    createdAt: past,
    updatedAt: past,
  }));

  // Forged role mismatch inside valid batch fails
  await assertFails((async () => {
    const batch = viewerDb.batch();
    batch.update(viewerDb.collection("invitations").doc(INVITE_HASH), {
      status: "REDEEMED",
      redeemedBy: VIEWER_UID,
      updatedAt: new Date(Date.now() - 500),
    });
    batch.set(viewerDb.collection("registrationRequests").doc(VIEWER_UID), {
      uid: VIEWER_UID,
      email: VIEWER_EMAIL,
      displayName: "New Member",
      invitationHash: INVITE_HASH,
      requestedRole: "ADMIN", // invite is DATA_ENTRY!
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
    await batch.commit();
  })());

  // Legitimate atomic redemption + matching registrationRequest succeeds
  await assertSucceeds((async () => {
    const batch = viewerDb.batch();
    batch.update(viewerDb.collection("invitations").doc(INVITE_HASH), {
      status: "REDEEMED",
      redeemedBy: VIEWER_UID,
      updatedAt: new Date(Date.now() - 500),
    });
    batch.set(viewerDb.collection("registrationRequests").doc(VIEWER_UID), {
      uid: VIEWER_UID,
      email: VIEWER_EMAIL,
      displayName: "New Member",
      invitationHash: INVITE_HASH,
      requestedRole: "DATA_ENTRY",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
    await batch.commit();
  })());

  // Replay fails because invitation is already REDEEMED
  await assertFails(viewerDb.collection("invitations").doc(INVITE_HASH).update({
    status: "REDEEMED",
    redeemedBy: VIEWER_UID,
    updatedAt: new Date(Date.now() - 200),
  }));

  // Self-approval of registrationRequest denied even if somehow admin
  await assertFails(viewerDb.collection("registrationRequests").doc(VIEWER_UID).update({
    status: "APPROVED",
    reviewedBy: VIEWER_UID,
    notes: "self",
    updatedAt: new Date(Date.now() - 200),
  }));

  // Seed a pending request for ADMIN to test self-approval block on admin UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("invitations").doc(INVITE_HASH_2).set({
      codeHash: INVITE_HASH_2,
      invitedEmail: ADMIN_EMAIL,
      assignedRole: "MANAGER",
      createdBy: OWNER_UID,
      status: "REDEEMED",
      redeemedBy: ADMIN_UID,
      expiresAt: future,
      createdAt: past,
      updatedAt: past,
    });
    await ctx.firestore().collection("registrationRequests").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Admin Self",
      invitationHash: INVITE_HASH_2,
      requestedRole: "MANAGER",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
  });
  await assertFails(adminDb.collection("registrationRequests").doc(ADMIN_UID).update({
    status: "APPROVED",
    reviewedBy: ADMIN_UID,
    notes: "self-approve",
    updatedAt: new Date(Date.now() - 200),
  }));

  // Valid approval of VIEWER request by ADMIN succeeds
  await assertSucceeds(adminDb.collection("registrationRequests").doc(VIEWER_UID).update({
    status: "APPROVED",
    reviewedBy: ADMIN_UID,
    notes: "verified",
    updatedAt: new Date(Date.now() - 200),
  }));
});

test("10. Audit logs restrict non-admin action spoofing and remain strictly immutable", async () => {
  const past = new Date(Date.now() - 2000);
  await seedStandardUsers(past);

  const viewerDb = testEnv.authenticatedContext(VIEWER_UID, {
    email: VIEWER_EMAIL,
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();

  // Non-admin cannot spoof SUPER_ADMIN_BOOTSTRAP audit event
  await assertFails(viewerDb.collection("auditLogs").doc("evt_spoof").set({
    actorUid: VIEWER_UID,
    targetUid: VIEWER_UID,
    action: "SUPER_ADMIN_BOOTSTRAP",
    result: "SUCCESS",
    summary: "Fake bootstrap",
    timestamp: past,
  }));

  // Non-admin CAN log own REGISTRATION_SUBMITTED
  await assertSucceeds(viewerDb.collection("auditLogs").doc("evt_reg").set({
    actorUid: VIEWER_UID,
    targetUid: VIEWER_UID,
    action: "REGISTRATION_SUBMITTED",
    result: "SUCCESS",
    summary: "Submitted invitation",
    timestamp: past,
  }));

  // Future timestamp rejected
  await assertFails(ownerDb.collection("auditLogs").doc("evt_future").set({
    actorUid: OWNER_UID,
    targetUid: VIEWER_UID,
    action: "USER_APPROVED",
    result: "SUCCESS",
    summary: "Future tamper",
    timestamp: new Date(Date.now() + 60000),
  }));

  // Tamper and delete rejected even for SUPER_ADMIN
  await assertFails(ownerDb.collection("auditLogs").doc("evt_reg").update({
    summary: "Tampered",
  }));
  await assertFails(ownerDb.collection("auditLogs").doc("evt_reg").delete());
});

test("11. Re-invitation after REJECTED is blocked until a SUPER_ADMIN purges the stale request (LC-07)", async () => {
  const past = new Date(Date.now() - 5000);
  const recent = new Date(Date.now() - 500);
  const future = new Date(Date.now() + 86400000);
  await seedStandardUsers(past);

  const REJECTED_UID = "rejected_1";
  const REJECTED_EMAIL = "rejected@ward6.example";
  const FIRST_HASH = "e".repeat(64);
  const REINVITE_HASH = "f".repeat(64);

  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const secondSuperDb = testEnv.authenticatedContext(SECOND_SUPER_UID, { email: SECOND_SUPER_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const rejectedDb = testEnv.authenticatedContext(REJECTED_UID, { email: REJECTED_EMAIL, email_verified: true }).firestore();

  const invitation = (hash) => ({
    codeHash: hash,
    invitedEmail: REJECTED_EMAIL,
    assignedRole: "VIEWER",
    createdBy: OWNER_UID,
    status: "OPEN",
    expiresAt: future,
    createdAt: past,
    updatedAt: past,
  });
  const redeemAndRequest = (db, hash) => (async () => {
    const batch = db.batch();
    batch.update(db.collection("invitations").doc(hash), {
      status: "REDEEMED",
      redeemedBy: REJECTED_UID,
      updatedAt: recent,
    });
    batch.set(db.collection("registrationRequests").doc(REJECTED_UID), {
      uid: REJECTED_UID,
      email: REJECTED_EMAIL,
      displayName: "Rejected Member",
      invitationHash: hash,
      requestedRole: "VIEWER",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
    await batch.commit();
  })();

  // Step 1: first invitation -> redemption -> PENDING request
  await assertSucceeds(ownerDb.collection("invitations").doc(FIRST_HASH).set(invitation(FIRST_HASH)));
  await assertSucceeds((async () => {
    const batch = rejectedDb.batch();
    batch.update(rejectedDb.collection("invitations").doc(FIRST_HASH), { status: "REDEEMED", redeemedBy: REJECTED_UID, updatedAt: recent });
    batch.set(rejectedDb.collection("users").doc(REJECTED_UID), makeUser(REJECTED_UID, "Rejected Member", REJECTED_EMAIL, "VIEWER", "PENDING", past));
    batch.set(rejectedDb.collection("registrationRequests").doc(REJECTED_UID), {
      uid: REJECTED_UID,
      email: REJECTED_EMAIL,
      displayName: "Rejected Member",
      invitationHash: FIRST_HASH,
      requestedRole: "VIEWER",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    });
    await batch.commit();
  })());

  // Step 2: ADMIN rejects the request (request + profile updated together, version bumped)
  await assertSucceeds(adminDb.collection("registrationRequests").doc(REJECTED_UID).update({
    status: "REJECTED",
    reviewedBy: ADMIN_UID,
    notes: "not verified",
    updatedAt: recent,
  }));
  await assertSucceeds(adminDb.collection("users").doc(REJECTED_UID).update({
    role: "VIEWER",
    status: "REJECTED",
    approvedBy: ADMIN_UID,
    approvedAt: recent,
    permissionVersion: 2,
    updatedAt: recent,
  }));
  await assertFails(rejectedDb.collection("users").get());

  // Step 3: owner issues a brand-new invitation for the same email
  await assertSucceeds(ownerDb.collection("invitations").doc(REINVITE_HASH).set(invitation(REINVITE_HASH)));

  // Step 4: re-demption is BLOCKED while the stale registrationRequests/{uid} document exists
  // (set() on an existing doc is an update, and non-admins may not update requests)
  await assertFails(redeemAndRequest(rejectedDb, REINVITE_HASH));

  // Step 5: neither the rejected user nor a delegated ADMIN may purge the stale request
  await assertFails(rejectedDb.collection("registrationRequests").doc(REJECTED_UID).delete());
  await assertFails(adminDb.collection("registrationRequests").doc(REJECTED_UID).delete());
  await assertSucceeds(adminDb.collection("registrationRequests").doc(REJECTED_UID).get());

  // Step 6: an active SUPER_ADMIN purges the stale request
  await assertSucceeds(secondSuperDb.collection("registrationRequests").doc(REJECTED_UID).delete());

  // Step 7: re-invitation now succeeds and the account can be re-approved as ACTIVE
  await assertSucceeds(redeemAndRequest(rejectedDb, REINVITE_HASH));
  await assertSucceeds(adminDb.collection("registrationRequests").doc(REJECTED_UID).update({
    status: "APPROVED",
    reviewedBy: ADMIN_UID,
    notes: "verified",
    updatedAt: recent,
  }));
  await assertSucceeds(adminDb.collection("users").doc(REJECTED_UID).update({
    role: "VIEWER",
    status: "ACTIVE",
    approvedBy: ADMIN_UID,
    approvedAt: recent,
    permissionVersion: 3,
    updatedAt: recent,
  }));
});
