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

test("Unauthenticated user cannot read or write any user profile or subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("inscriptions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Silva",
      whatsappPhone: "+244923000111",
      category: "Feminino",
      position: "Direita",
      level: "Intermédio",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated user can create and update own profile and reject ghost fields or cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Silva",
      whatsappPhone: "+244923000111",
      category: "Feminino",
      position: "Direita",
      level: "Intermédio",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      level: "Avançado",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field fails
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob",
      whatsappPhone: "+244923000222",
      category: "Masculino",
      position: "Ambos",
      level: "Iniciante",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Authenticated user can manage inscriptions, fixed partners, winners, and bot messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create inscription without @DocumentId id field
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inscriptions").doc("insc_1").set({
      userId: ALICE_UID,
      name: "Sérgio Miranda",
      category: "Masculino",
      whatsappPhone: "+244923423061",
      inscribedAtMs: Date.now() - 5000,
      confirmedNotified: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update fixedPartnerId and confirmedNotified
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inscriptions").doc("insc_1").update({
      fixedPartnerId: "insc_2",
      fixedPartnerName: "Ana Silva",
      confirmedNotified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("inscriptions").doc("insc_bad").set({
      userId: ALICE_UID,
      name: "Future Player",
      category: "Masculino",
      inscribedAtMs: Date.now(),
      confirmedNotified: false,
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Reject cross-user list
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("inscriptions").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("inscriptions").get());

  // Winners CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("winners").doc("win_1").set({
      userId: ALICE_UID,
      title: "Campeões Campo 4",
      date: "Sábado",
      player1: "Sérgio Miranda",
      player2: "Vânio Guerreiro",
      score: "6-4",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bot messages CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bot_messages").doc("msg_1").set({
      userId: ALICE_UID,
      sender: "bot",
      text: "Lista de sábado criada com sucesso!",
      actionSummary: "Lista gerada",
      createdAt: created,
      updatedAt: created,
    })
  );
});
