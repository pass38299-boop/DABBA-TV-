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

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      preferredQuality: "1080p HD",
      autoEpisodeCheck: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and update user profile; cross-user and list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Vamsi",
      email: "vamsi@example.com",
      bio: "Anime lover",
      favoriteGenres: ["Action", "Fantasy"],
      preferredQuality: "4K HDR",
      autoEpisodeCheck: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Vamsi K",
      preferredQuality: "1080p HD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject listing all users (PII isolation)
  await assertFails(aliceDb.collection("users").get());
  // Reject Bob reading/updating Alice
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Bob Takeover",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject future timestamp tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner watchlist CRUD, ghost field denial, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const entryRef = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("52991");
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      malId: 52991,
      title: "Frieren: Beyond Journey's End",
      imageUrl: "https://cdn.myanimelist.net/images/anime/1015/138006.jpg",
      mediaType: "TV",
      status: "WATCHING",
      score: 9.3,
      episodesTotal: 28,
      episodesWatched: 12,
      genres: ["Adventure", "Drama", "Fantasy"],
      airingStatus: "Finished Airing",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  await assertSucceeds(
    entryRef.update({
      episodesWatched: 13,
      status: "WATCHING",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt overwrite
  await assertFails(
    entryRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId 'id' leak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("16498").set({
      id: "16498",
      userId: ALICE_UID,
      malId: 16498,
      title: "Attack on Titan",
      imageUrl: "https://example.com/aot.jpg",
      mediaType: "TV",
      status: "COMPLETED",
      score: 8.5,
      episodesTotal: 25,
      episodesWatched: 25,
      genres: ["Action"],
      airingStatus: "Finished Airing",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject Bob accessing Alice's watchlist
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("52991").delete()
  );
});

test("Owner history and downloads CRUD and validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("52991").set({
      userId: ALICE_UID,
      malId: 52991,
      title: "Frieren: Beyond Journey's End",
      imageUrl: "https://cdn.myanimelist.net/images/anime/1015/138006.jpg",
      episodeNumber: 4,
      episodeTitle: "The Land Where Souls Rest",
      positionSeconds: 420,
      durationSeconds: 1440,
      genres: ["Adventure", "Fantasy"],
      createdAt: created,
      updatedAt: created,
    })
  );

  const dlRef = aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("52991_ep4");
  await assertSucceeds(
    dlRef.set({
      userId: ALICE_UID,
      malId: 52991,
      title: "Frieren: Beyond Journey's End",
      episodeNumber: 4,
      imageUrl: "https://cdn.myanimelist.net/images/anime/1015/138006.jpg",
      quality: "1080p HD",
      localFilePath: "/data/user/0/com.aistudio.aniglass.vxrnkp/files/downloads/52991_ep4.mp4",
      fileSizeBytes: 18500000,
      downloadState: "DOWNLOADING",
      progressPercent: 40,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    dlRef.update({
      downloadState: "COMPLETED",
      progressPercent: 100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid progressPercent > 100
  await assertFails(
    dlRef.update({
      progressPercent: 150,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
