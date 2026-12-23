const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_tutor_01";
const BOB_UID = "bob_tutor_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validWorkingHours() {
  const days = [
    "MONDAY",
    "TUESDAY",
    "WEDNESDAY",
    "THURSDAY",
    "FRIDAY",
    "SATURDAY",
    "SUNDAY",
  ];
  const map = {};
  for (const d of days) {
    map[d] = {
      enabled: d !== "SUNDAY",
      startMinute: 360,
      endMinute: 1380,
    };
  }
  return map;
}

function validSettingsPayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    primaryTimeZoneId: "Asia/Kolkata",
    selectedTimeZoneIds: [
      "America/New_York",
      "America/Chicago",
      "America/Denver",
      "America/Los_Angeles",
    ],
    customTimeZoneIds: [],
    workingHours: validWorkingHours(),
    seededDefaults: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSourcePayload(uid, name = "Tutela", colorHex = "#2563EB", sortOrder = 0, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name,
    colorHex,
    sortOrder,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user cannot read or write settings, sources, or blocks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sources").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("blocks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("profile")
      .set(validSettingsPayload(ALICE_UID))
  );
});

test("Owner can create, read, and partially update settings; shadow fields & primary TZ tampering rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("profile");

  await assertSucceeds(settingsRef.set(validSettingsPayload(ALICE_UID)));
  await assertSucceeds(settingsRef.get());

  // Partial update of timezones, split working hours, calendar links, theme & reminders succeeds
  const updatedWh = validWorkingHours();
  updatedWh.MONDAY = {
    enabled: true,
    startMinute: 240,
    endMinute: 1200,
    segments: [
      { startMinute: 240, endMinute: 660 },
      { startMinute: 1020, endMinute: 1200 },
    ],
  };
  updatedWh.SUNDAY = { enabled: true, startMinute: 480, endMinute: 1200, segments: [{ startMinute: 480, endMinute: 1200 }] };
  await assertSucceeds(
    settingsRef.update({
      selectedTimeZoneIds: ["America/New_York", "America/Phoenix", "Pacific/Honolulu"],
      customTimeZoneIds: ["Europe/London"],
      workingHours: updatedWh,
      googleCalendarSourceId: "src_tutela",
      calendarLinks: [
        {
          id: "link_tutela_1",
          label: "Tutela Feed",
          url: "https://calendar.google.com/calendar/ical/tutela/basic.ics",
          sourceId: "src_tutela",
          enabled: true,
        },
      ],
      themeId: "JAIPUR_TERRACOTTA",
      reminderEnabled: true,
      reminderMinutesBefore: 10,
      reminderToneUri: "content://settings/system/notification_sound",
      reminderToneTitle: "Default Notification",
      autoRefreshEnabled: true,
      tutorialCompleted: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Insecure http:// calendar link rejected by rules
  await assertFails(
    settingsRef.update({
      calendarLinks: [
        {
          id: "link_bad_http",
          label: "Insecure Feed",
          url: "http://evil.example.com/cal.ics",
          sourceId: "src_tutela",
          enabled: true,
        },
      ],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid themeId rejected
  await assertFails(
    settingsRef.update({
      themeId: "HACKED_THEME",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid reminderMinutesBefore rejected
  await assertFails(
    settingsRef.update({
      reminderMinutesBefore: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampering with primaryTimeZoneId fails
  await assertFails(
    settingsRef.update({
      primaryTimeZoneId: "America/New_York",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost / shadow field rejected
  await assertFails(
    settingsRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    settingsRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    settingsRef.update({
      selectedTimeZoneIds: ["America/New_York"],
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can CRUD sources; invalid colorHex and extra id field rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sourcesCol = aliceDb.collection("users").doc(ALICE_UID).collection("sources");

  await assertSucceeds(sourcesCol.doc("src_tutela").set(validSourcePayload(ALICE_UID, "Tutela", "#2563EB", 0)));
  await assertSucceeds(sourcesCol.get());

  await assertSucceeds(
    sourcesCol.doc("src_tutela").update({
      name: "Tutela SAT Prep",
      colorHex: "#0D9488",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Extra @DocumentId 'id' field rejected on create
  await assertFails(
    sourcesCol.doc("src_bad_id").set({
      id: "src_bad_id",
      ...validSourcePayload(ALICE_UID, "Turito", "#D97706", 1),
    })
  );

  // Invalid color hex rejected
  await assertFails(
    sourcesCol.doc("src_bad_color").set(validSourcePayload(ALICE_UID, "Turito", "blue", 1))
  );

  await assertSucceeds(sourcesCol.doc("src_tutela").delete());
});

test("Owner can CRUD SINGLE and WEEKLY blocks referencing existing source; orphan source and invalid times rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sourcesCol = aliceDb.collection("users").doc(ALICE_UID).collection("sources");
  const blocksCol = aliceDb.collection("users").doc(ALICE_UID).collection("blocks");

  await assertSucceeds(sourcesCol.doc("src_tutela").set(validSourcePayload(ALICE_UID, "Tutela", "#2563EB", 0)));

  const now = new Date(Date.now() - 2000);

  // SINGLE block create
  await assertSucceeds(
    blocksCol.doc("blk_single_1").set({
      userId: ALICE_UID,
      title: "Aarav — AP Calculus",
      sourceId: "src_tutela",
      blockKind: "BOOKED_CLASS",
      recurrenceType: "SINGLE",
      dateIso: "2026-12-05",
      daysOfWeek: [],
      startMinuteIst: 1080,
      endMinuteIst: 1140,
      notes: "Chapter 4 derivatives",
      createdAt: now,
      updatedAt: now,
    })
  );

  // WEEKLY block create with optional endDateIso
  await assertSucceeds(
    blocksCol.doc("blk_weekly_1").set({
      userId: ALICE_UID,
      title: "Turito Group Availability Hold",
      sourceId: "src_tutela",
      blockKind: "COMPANY_BLOCK",
      recurrenceType: "WEEKLY",
      daysOfWeek: ["MONDAY", "WEDNESDAY", "FRIDAY"],
      startDateIso: "2026-12-01",
      endDateIso: "2027-03-31",
      startMinuteIst: 1140,
      endMinuteIst: 1260,
      notes: "",
      studentTimeZoneId: "America/New_York",
      excludedDatesIso: ["2026-12-09"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // List blocks succeeds for owner
  await assertSucceeds(blocksCol.get());

  // Partial update succeeds (including externalEventId, syncOrigin, studentTimeZoneId, excludedDatesIso)
  await assertSucceeds(
    blocksCol.doc("blk_single_1").update({
      title: "Aarav — AP Calculus BC",
      startMinuteIst: 1050,
      endMinuteIst: 1140,
      notes: "Extended to 90 mins",
      externalEventId: "gcal_evt_98765",
      syncOrigin: "GOOGLE_CALENDAR",
      studentTimeZoneId: "America/Los_Angeles",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update adding excluded date on weekly series succeeds
  await assertSucceeds(
    blocksCol.doc("blk_weekly_1").update({
      excludedDatesIso: ["2026-12-09", "2026-12-16"],
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Invalid syncOrigin rejected
  await assertFails(
    blocksCol.doc("blk_single_1").update({
      syncOrigin: "UNKNOWN_ORIGIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Settings calendar sync update succeeds
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile");
  await assertSucceeds(settingsRef.set(validSettingsPayload(ALICE_UID)));
  await assertSucceeds(
    settingsRef.update({
      googleCalendarSyncEnabled: true,
      calendarIcsUrl: "https://calendar.google.com/calendar/ical/example/basic.ics",
      lastCalendarSyncAt: Date.now(),
      alarmEnabled: true,
      alarmMinutesBefore: 10,
      alarmToneUri: "",
      alarmToneTitle: "Default Alarm",
      autoUpdateEnabled: false,
      weekStartDay: "SUNDAY",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid weekStartDay rejected
  await assertFails(
    settingsRef.update({
      weekStartDay: "FUNDAY",
      updatedAt: new Date(Date.now() - 450),
    })
  );

  // Invalid alarmMinutesBefore rejected
  await assertFails(
    settingsRef.update({
      alarmMinutesBefore: 999,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Orphan sourceId fails on create
  await assertFails(
    blocksCol.doc("blk_orphan").set({
      userId: ALICE_UID,
      title: "Orphan Class",
      sourceId: "non_existent_source",
      blockKind: "BOOKED_CLASS",
      recurrenceType: "SINGLE",
      dateIso: "2026-12-05",
      daysOfWeek: [],
      startMinuteIst: 600,
      endMinuteIst: 660,
      notes: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // End time <= start time fails
  await assertFails(
    blocksCol.doc("blk_bad_time").set({
      userId: ALICE_UID,
      title: "Invalid Time",
      sourceId: "src_tutela",
      blockKind: "BOOKED_CLASS",
      recurrenceType: "SINGLE",
      dateIso: "2026-12-05",
      daysOfWeek: [],
      startMinuteIst: 1140,
      endMinuteIst: 1080,
      notes: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(blocksCol.doc("blk_single_1").delete());
});

test("Cross-user isolation: Bob cannot read or mutate Alice's settings, sources, or blocks", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("profile")
      .set(validSettingsPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("sources")
      .doc("src_1")
      .set(validSourcePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sources").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sources").doc("src_1").delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sources")
      .doc("src_spoof")
      .set(validSourcePayload(BOB_UID))
  );
});

test("app_meta/latest_release is read-only for signed-in users and denied for guests or client writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("app_meta").doc("latest_release").set({
      versionName: "2.3.0",
      versionCode: 4,
      releaseDate: "Jan 2027",
      title: "New Update Available",
      highlights: ["Faster sync"],
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(aliceDb.collection("app_meta").doc("latest_release").get());
  await assertFails(aliceDb.collection("app_meta").get());
  await assertFails(aliceDb.collection("app_meta").doc("other_doc").get());
  await assertFails(
    aliceDb.collection("app_meta").doc("latest_release").set({ versionCode: 999 })
  );
  await assertFails(unauthDb.collection("app_meta").doc("latest_release").get());
});

