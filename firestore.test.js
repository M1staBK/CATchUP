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

test("Unauthenticated user cannot read or write profiles, cats, or wifiRooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cats").get());
  await assertFails(unauthDb.collection("wifiRooms").doc("MEOW42").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "RogueCat",
      matchesPlayed: 0,
      wins: 0,
      totalCoins: 0,
      trapKills: 0,
      activeCatId: "cat_1",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update UserProfile and CatProfile loadouts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Whiskers",
      matchesPlayed: 0,
      wins: 0,
      totalCoins: 0,
      trapKills: 0,
      activeCatId: "cat_1",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_1").set({
      name: "Mochi",
      earType: "LYNX",
      tailType: "PLUME",
      furPattern: "CALICO",
      bodyShape: "CHONK",
      primaryColorHex: "#FF9F1C",
      secondaryColorHex: "#FFFFFF",
      eyeColorHex: "#2EC4B6",
      outfitId: "CROWN",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_1").update({
      outfitId: "GOGGLES",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation and ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_2").set({
      id: "cat_2",
      name: "GhostIdCat",
      earType: "CLASSIC",
      tailType: "WHIP",
      furPattern: "SOLID",
      bodyShape: "SLEEK",
      primaryColorHex: "#FF4D6D",
      secondaryColorHex: "#FFB703",
      eyeColorHex: "#24163D",
      outfitId: "NONE",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user access to profiles and cats is denied", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_1").set({
      name: "Mochi",
      earType: "CLASSIC",
      tailType: "PLUME",
      furPattern: "TABBY",
      bodyShape: "SLEEK",
      primaryColorHex: "#FF9F1C",
      secondaryColorHex: "#24163D",
      eyeColorHex: "#2EC4B6",
      outfitId: "CROWN",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cats").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cats").doc("cat_1").update({
      name: "Stolen",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("WifiRoom lookup by code succeeds; unfiltered list and terminal updates fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("wifiRooms").doc("MEOW42").set({
      hostUserId: ALICE_UID,
      hostName: "Whiskers",
      roomCode: "MEOW42",
      hostIp: "192.168.1.44",
      tcpPort: 24501,
      udpPort: 24502,
      stageId: "YARN_MEADOW",
      status: "WAITING",
      playerCount: 1,
      maxPlayers: 4,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(bobDb.collection("wifiRooms").doc("MEOW42").get());
  await assertSucceeds(
    aliceDb.collection("wifiRooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("wifiRooms").get());
  await assertFails(
    bobDb.collection("wifiRooms").doc("MEOW42").update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("wifiRooms").doc("MEOW42").update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal CLOSED state cannot be reopened
  await assertFails(
    aliceDb.collection("wifiRooms").doc("MEOW42").update({
      status: "WAITING",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
