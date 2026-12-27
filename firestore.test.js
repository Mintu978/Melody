const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_melody_01";
const BOB_UID = "bob_melody_02";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

const pastTime = (msAgo = 5000) => new Date(Date.now() - msAgo);

function validTrackPayload(ownerUid, visibility = "public") {
  return {
    userId: ownerUid,
    title: "Addis Midnight Tizita",
    artist: "Selamawit Bekele",
    releaseType: "Single",
    genre: "Tizita",
    language: "Bilingual",
    visibility,
    status: "live",
    explicit: false,
    durationMs: 214000,
    bpm: 84,
    lufsTarget: -14.0,
    coverKey: "tizita",
    lyricsGeez: "በሌሊት ብርሃን ውስጥ ናፍቆት ይዘምራል",
    lyricsRomanized: "Belelit birhan wist nafkot yizemral",
    lyricsEnglish: "In the midnight glow longing sings aloud",
    lyricsLrc: "[00:00.00] በሌሊት ብርሃን ውስጥ ናፍቆት ይዘምራል",
    lyricsOffsetMs: 0,
    playCount: 0,
    likesCount: 0,
    createdAt: pastTime(10000),
    updatedAt: pastTime(10000),
  };
}

test("Unauthenticated users cannot read or write profiles, tracks, or releases", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("tracks").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("appReleases").where("buildStatus", "==", "success").get());
  await assertFails(unauthDb.collection("tracks").doc("track_1").set(validTrackPayload(ALICE_UID)));
});

test("User profile: owner-only PII isolation and strict update keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Melody",
      email: "alice@example.com",
      dataSaverMode: true,
      networkPolicy: "metered_patch_ok",
      installedCommitSha: "a1b2c3d",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or modify Alice's private profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Alice can update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dataSaverMode: false,
      updatedAt: pastTime(1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Tracks: create, visibility enforcement, owner update, playCount +1, and unfiltered query denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("tracks").doc("track_pub").set(validTrackPayload(ALICE_UID, "public")));
  await assertSucceeds(aliceDb.collection("tracks").doc("track_priv").set(validTrackPayload(ALICE_UID, "private")));

  // Reject @DocumentId `id` field in payload
  await assertFails(
    aliceDb.collection("tracks").doc("track_bad").set({ id: "track_bad", ...validTrackPayload(ALICE_UID, "public") })
  );

  // Filtered queries match rules
  await assertSucceeds(bobDb.collection("tracks").where("visibility", "==", "public").get());
  await assertSucceeds(aliceDb.collection("tracks").where("userId", "==", ALICE_UID).get());
  // Unfiltered query rejected
  await assertFails(bobDb.collection("tracks").get());

  // Private track blocked for Bob
  await assertFails(bobDb.collection("tracks").doc("track_priv").get());
  // Public track readable for Bob
  await assertSucceeds(bobDb.collection("tracks").doc("track_pub").get());

  // Bob can increment playCount by exactly +1 on public track
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_pub").update({
      playCount: 1,
      updatedAt: pastTime(1000),
    })
  );
  // Bob cannot jump playCount or edit title
  await assertFails(
    bobDb.collection("tracks").doc("track_pub").update({
      playCount: 99,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    bobDb.collection("tracks").doc("track_pub").update({
      title: "Hijacked Title",
      updatedAt: pastTime(500),
    })
  );

  // Alice can adjust lyricsOffsetMs
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_pub").update({
      lyricsOffsetMs: -250,
      updatedAt: pastTime(400),
    })
  );

  // Bob cannot delete Alice's track
  await assertFails(bobDb.collection("tracks").doc("track_pub").delete());

  // Alice CAN delete a track within 24 hours of upload
  await assertSucceeds(aliceDb.collection("tracks").doc("track_priv").delete());

  // Track older than 24 hours CANNOT be deleted even by the owner
  const oldTime = pastTime(25 * 60 * 60 * 1000);
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_old").set({
      ...validTrackPayload(ALICE_UID, "public"),
      createdAt: oldTime,
      updatedAt: oldTime,
    })
  );
  await assertFails(aliceDb.collection("tracks").doc("track_old").delete());
});

test("Comments: public track comments allowed with denormalized visibility", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("tracks").doc("track_c1").set(validTrackPayload(ALICE_UID, "public")));
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_c1").collection("comments").doc("c1").set({
      userId: BOB_UID,
      authorName: "Bob",
      trackId: "track_c1",
      trackVisibility: "public",
      body: "The bridge melody at 1:12 is unforgettable!",
      timestampMs: 72000,
      createdAt: pastTime(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_c1").collection("comments").where("trackVisibility", "==", "public").get()
  );
  await assertFails(
    aliceDb.collection("tracks").doc("track_c1").collection("comments").doc("c1").delete()
  );
});

test("User subcollections: playlists, likedTracks, lyricsDrafts, listeningHistory are owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_1").set({
      userId: ALICE_UID,
      name: "Late Night Addis",
      description: "Tizita and jazz essentials",
      trackIds: ["track_pub"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("playlists").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("playlists").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("likedTracks").doc("track_pub").set({
      userId: ALICE_UID,
      trackId: "track_pub",
      title: "Addis Midnight Tizita",
      artist: "Selamawit Bekele",
      coverKey: "tizita",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("lyricsDrafts").doc("draft_1").set({
      userId: ALICE_UID,
      title: "Morning Hope",
      language: "Amharic Ge'ez",
      genre: "Mezmur",
      mood: "Peaceful",
      bpm: 78,
      topic: "Dawn over Entoto hills",
      lyricsGeez: "በማለዳ ብርሃን ሰላምህን አገኘሁ",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("listeningHistory").doc("h_1").set({
      userId: ALICE_UID,
      trackId: "track_pub",
      title: "Addis Midnight Tizita",
      artist: "Selamawit Bekele",
      coverKey: "tizita",
      durationMs: 214000,
      playedAt: now,
    })
  );
});

test("AppReleases: read-only for signed-in users on successful commits only", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("appReleases").doc("rel_ok").set({
      commitSha: "9f8e7d6",
      versionName: "1.2.0",
      versionCode: 12,
      channel: "stable",
      buildStatus: "success",
      patchType: "bsdiff",
      patchSizeBytes: 348160,
      fullSizeBytes: 24117248,
      sha256Hash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      releaseNotes: "Improved Amharic lyric alignment and DSP bass headroom",
      createdAt: pastTime(60000),
    });
    await db.collection("appReleases").doc("rel_fail").set({
      commitSha: "bad0001",
      versionName: "1.2.1",
      versionCode: 13,
      channel: "beta",
      buildStatus: "failed",
      patchSizeBytes: 1000,
      fullSizeBytes: 20000000,
      sha256Hash: "0000",
      releaseNotes: "Failed CI build",
      createdAt: pastTime(30000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("appReleases").where("buildStatus", "==", "success").get());
  await assertFails(aliceDb.collection("appReleases").doc("rel_fail").get());
  await assertFails(aliceDb.collection("appReleases").doc("rel_ok").delete());
});

test("Songs: public read allowed; only verified admins can write valid YouTube entries", async () => {
  const sampleId = "dQw4w9WgXcQ";
  const songPayload = {
    youtubeId: sampleId,
    title: "Tizita Classic",
    artist: "Hope Music Ethiopia",
    thumbnail: `https://i.ytimg.com/vi/${sampleId}/hqdefault.jpg`,
    duration: "4:13",
    durationMs: 253000,
    category: "Tizita",
    tags: ["Amharic", "Tizita"],
    publishedAt: "2024-01-15T12:00:00Z",
    addedAt: pastTime(2000),
    source: "youtube",
    visibility: "public",
  };

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid_01", { admin: true }).firestore();

  // Regular user and unauthenticated user cannot write
  await assertFails(unauthDb.collection("songs").doc(sampleId).set(songPayload));
  await assertFails(aliceDb.collection("songs").doc(sampleId).set(songPayload));

  // Admin can write valid payload
  await assertSucceeds(adminDb.collection("songs").doc(sampleId).set(songPayload));

  // Admin write with non-https thumbnail or mismatched youtubeId is rejected
  await assertFails(
    adminDb.collection("songs").doc(sampleId).set({
      ...songPayload,
      thumbnail: "http://insecure.example.com/thumb.jpg",
    })
  );
  await assertFails(
    adminDb.collection("songs").doc("otherId123").set(songPayload)
  );

  // Public unauthenticated read and list are allowed
  await assertSucceeds(unauthDb.collection("songs").doc(sampleId).get());
  await assertSucceeds(unauthDb.collection("songs").limit(10).get());

  // Non-admin cannot delete; admin can delete
  await assertFails(aliceDb.collection("songs").doc(sampleId).delete());
  await assertSucceeds(adminDb.collection("songs").doc(sampleId).delete());
});

