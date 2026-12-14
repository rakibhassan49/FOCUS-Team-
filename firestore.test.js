const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const nowDate = () => new Date();

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const LEADER_UID = "leader_001";
const ADMIN_UID = "admin_001";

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

test("Unauthenticated user cannot read or list prospects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("prospects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Owner can create and read their own user profile; stranger cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      email: "arif@example.com",
      leaderCode: "FC1001",
      isActive: false,
      ancestorUids: [LEADER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  await assertSucceeds(leaderDb.collection("users").doc(ALICE_UID).get());

  // Owner and upline ancestor can update challengeStats; stranger or unexpected field fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 88.5, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(
    leaderDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 91.0, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 99.0, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertFails(
    leaderDb.collection("users").doc(ALICE_UID).update({
      name: "Tampered by leader",
      updatedAt: nowDate(),
    })
  );
});

test("Prospect creation, upline read, stranger denial, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  const validProspect = {
    ownerUid: ALICE_UID,
    ownerName: "আরিফ রহমান",
    ancestorUids: [LEADER_UID],
    namePrimary: "মোঃ করিম",
    phones: ["01812-345678"],
    normalizedPhones: ["01812345678"],
    status: "LEAD",
    createdDateBdt: "2026-11-15",
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("prospects").doc("p_1").set(validProspect));

  // Ghost field rejection
  await assertFails(
    aliceDb.collection("prospects").doc("p_2").set({
      ...validProspect,
      ghostField: "hack",
    })
  );

  // Stranger Bob cannot read Alice's prospect
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("prospects").doc("p_1").get());
  await assertFails(bobDb.collection("prospects").get());

  // Upline Leader can read & query downline prospects
  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  await assertSucceeds(leaderDb.collection("prospects").doc("p_1").get());
  await assertSucceeds(
    leaderDb.collection("prospects").where("ancestorUids", "array-contains", LEADER_UID).get()
  );
});

test("Phone registry allows exact lookup by signed-in user and blocks list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("phone_registry").doc("01812345678").set({
      normalizedPhone: "01812345678",
      ownerUid: ALICE_UID,
      ownerName: "আরিফ রহমান",
      prospectId: "p_1",
      createdDateBdt: "2026-11-15",
      status: "LEAD",
      updatedAt: now,
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("phone_registry").doc("01812345678").get());
  await assertFails(bobDb.collection("phone_registry").get());
});

test("Admin-only school content enforces admin check and verified email check", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("school_tips").doc("t_1").set({
      title: "Fake Tip",
      details: "Details",
      createdByUid: ALICE_UID,
      createdAt: nowDate(),
    })
  );

  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "moshiurrahaman2013@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofAdminDb.collection("school_tips").doc("t_2").set({
      title: "Spoof Tip",
      details: "Details",
      createdByUid: "spoof_uid",
      createdAt: nowDate(),
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.collection("school_tips").doc("t_1").set({
      title: "Real Tip",
      details: "Valid coaching details",
      createdByUid: ADMIN_UID,
      publishDateBdt: "2026-12-13",
      isPublished: false,
      staggerPerUser: true,
      userDeliveryDates: { [ALICE_UID]: "2026-12-13", [BOB_UID]: "2026-12-14" },
      notifiedUids: [ALICE_UID],
      createdAt: nowDate(),
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(aliceDb.collection("school_tips").get());

  // Admin can edit and delete tips; non-admin cannot
  await assertFails(
    aliceDb.collection("school_tips").doc("t_1").update({
      title: "Hacked Tip",
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("school_tips").doc("t_1").update({
      title: "Edited Real Tip",
      updatedAt: nowDate(),
    })
  );
  await assertFails(aliceDb.collection("school_tips").doc("t_1").delete());
  await assertSucceeds(adminDb.collection("school_tips").doc("t_1").delete());
});

test("Prospect allows occupationDetail and app_config restricts OTA update fields to Admin", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("prospects").doc("p_occ").set({
      ownerUid: ALICE_UID,
      ownerName: "আরিফ রহমান",
      ancestorUids: [LEADER_UID],
      namePrimary: "তানভীর হাসান",
      occupation: "চাকরী",
      occupationDetail: "ব্যাংক কর্মকর্তা",
      phones: ["01712-345678"],
      normalizedPhones: ["01712345678"],
      status: "LEAD",
      createdDateBdt: "2026-11-15",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot publish app_config updates
  await assertFails(
    aliceDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateUrl: "https://example.com/focus.apk",
      releaseNotes: "নতুন ফিচার",
      liveNoticeBanner: "আপডেট প্রকাশিত",
      configSyncVersion: 1,
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );

  // Admin can publish OTA update config, and signed-in agents can read it
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateUrl: "https://example.com/focus.apk",
      releaseNotes: "নতুন ফিচার",
      liveNoticeBanner: "আপডেট প্রকাশিত",
      configSyncVersion: 1,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());
});

test("User directory and team meetings enforce participant scoping and join-only updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  const now = nowDate();

  // Signed-in user can publish own user_directory entry, cannot spoof another uid
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      branch: "ঢাকা",
      leaderCode: "10001",
      isActive: true,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "হ্যাক",
      designation: "AM",
      leaderCode: "10001",
      isActive: true,
      updatedAt: now,
    })
  );

  // Alice creates a selected meeting inviting LEADER_UID only (not BOB_UID)
  const meetingDoc = {
    title: "সাপ্তাহিক টিম মিটিং",
    meetingType: "MEETING",
    description: "লক্ষ্যমাত্রা পর্যালোচনা",
    dateBdt: "2026-12-06",
    timeBdt: "সকাল ১০:০০",
    startTime24: "10:00",
    placeOrLink: "জুম লিংক",
    audienceType: "SELECTED",
    organizerUid: ALICE_UID,
    organizerName: "আরিফ রহমান",
    organizerDesignation: "UM",
    invitedUids: [LEADER_UID],
    participantUids: [ALICE_UID, LEADER_UID],
    joinedUids: [],
    joinedNames: [],
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(aliceDb.collection("meetings").doc("m_1").set(meetingDoc));

  // Uninvited Bob cannot read SELECTED meeting
  await assertFails(bobDb.collection("meetings").doc("m_1").get());

  // Invited Leader can read and join (updating only joinedUids, joinedNames, updatedAt), but cannot edit title
  await assertSucceeds(leaderDb.collection("meetings").doc("m_1").get());
  await assertSucceeds(
    leaderDb.collection("meetings").doc("m_1").update({
      joinedUids: [LEADER_UID],
      joinedNames: ["লিডার"],
      updatedAt: now,
    })
  );
  await assertFails(
    leaderDb.collection("meetings").doc("m_1").update({
      title: "পরিবর্তিত শিরোনাম",
      updatedAt: now,
    })
  );
});

test("Permanent numeric leaderCode is locked against non-admin overwrite and school_tips reads enforce strict owner/admin access", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = nowDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      email: "arif@example.com",
      leaderCode: "10005",
      isActive: true,
      ancestorUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin user cannot overwrite permanent numeric leaderCode (>= 10000)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      leaderCode: "10099",
      updatedAt: nowDate(),
    })
  );

  // Non-admin can update other profile fields while keeping leaderCode unchanged
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      leaderCode: "10005",
      phone: "01712345678",
      updatedAt: nowDate(),
    })
  );

  // Admin can publish scheduled school_tip + global mandatory update + cycle history
  await assertSucceeds(
    adminDb.collection("school_tips").doc("tip_sched").set({
      title: "আগামীকালের টিপস",
      details: "বিস্তারিত কৌশল",
      createdByUid: ADMIN_UID,
      publishDateBdt: "2026-12-20",
      isPublished: false,
      publishedAtMs: 0,
      publishedAtBdt: "",
      createdAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      currentCycleStartDateBdt: "2026-11-16",
      currentCycleEndDateBdt: "2026-12-15",
      cycleHistory: [{ startDateBdt: "2026-10-16", endDateBdt: "2026-11-15", monthKey: "2026-11" }],
      latestVersionCode: 2,
      latestVersionName: "1.0.1",
      previousVersionCode: 1,
      previousVersionName: "1.0.0",
      updateUrl: "https://github.com/rakibhassan49/FOCUS/releases/download/v1.0.0/FOCUS.apk",
      releaseNotes: "জরুরি বাগ ফিক্স",
      liveNoticeBanner: "",
      mandatoryUpdate: true,
      updateAnnouncedAtMs: 1765000000000,
      updateReleaseNonce: 2,
      configSyncVersion: 2,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );

  // Alice records read receipt under /school_tips/tip_sched/reads/ALICE_UID; Bob cannot list or spoof
  await assertSucceeds(
    aliceDb.collection("school_tips").doc("tip_sched").collection("reads").doc(ALICE_UID).set({
      tipId: "tip_sched",
      uid: ALICE_UID,
      userName: "আরিফ রহমান",
      email: "arif@example.com",
      phone: "01712345678",
      seenAtBdt: "১২/১২/২০২৬, সকাল ১০:০০",
      seenAtMs: 1765000001000,
    })
  );
  await assertFails(
    bobDb.collection("school_tips").doc("tip_sched").collection("reads").doc(ALICE_UID).set({
      tipId: "tip_sched",
      uid: ALICE_UID,
      userName: "Fake",
      seenAtBdt: "now",
      seenAtMs: 1,
    })
  );
  await assertFails(bobDb.collection("school_tips").doc("tip_sched").collection("reads").get());
  await assertSucceeds(adminDb.collection("school_tips").doc("tip_sched").collection("reads").get());

  // User directory supports email, phone, photoUrl
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      branch: "ঢাকা",
      leaderCode: "10005",
      email: "arif@example.com",
      phone: "01712345678",
      photoUrl: "https://example.com/photo.jpg",
      isActive: true,
      updatedAt: now,
    })
  );

  // Admin can permanently delete user attendance, logs, notifications, and profile
  await assertSucceeds(
    aliceDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).set({
      uid: ALICE_UID,
      dateBdt: "2026-12-12",
      isCheckedIn: true,
      totalMinutes: 10,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).delete());
  await assertSucceeds(adminDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).delete());
  await assertSucceeds(adminDb.collection("user_directory").doc(ALICE_UID).delete());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).delete());
});

