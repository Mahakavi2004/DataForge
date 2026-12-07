const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSchemaPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "E-Commerce Core",
    description: "Customers, orders, and line items",
    sourceFormat: "SQL_DDL",
    rawDdl: "CREATE TABLE customers (id INT PRIMARY KEY, email VARCHAR(120));",
    tables: [
      {
        name: "customers",
        rowMultiplier: 1,
        fields: [
          {
            name: "id",
            rawType: "INT",
            semanticType: "PRIMARY_KEY_INT",
            primaryKey: true,
            nullable: false,
            maxLength: 11,
            foreignTable: "",
            foreignColumn: "",
          },
        ],
      },
    ],
    seed: 42,
    defaultRowsPerTable: 1000,
    edgeCaseRatePct: 15,
    includeSpecialChars: true,
    includeLongStrings: true,
    includeIrregularEmails: true,
    includeNullables: true,
    anonymizePii: true,
    lastGeneratedRows: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRunPayload(uid, overrides = {}) {
  return {
    userId: uid,
    schemaId: "schema_1",
    schemaName: "E-Commerce Core",
    seed: 42,
    rowsGenerated: 5000,
    edgeCasesInjected: 750,
    exportFormat: "SQL",
    durationMs: 145,
    createdAt: new Date(Date.now() - 1000),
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

test("Unauthenticated user cannot read or write profiles, schemas, or runs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("schemas").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("schema_1")
      .set(validSchemaPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
});

test("Owner can create, update, list, and delete their profile and schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  const schemaRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("schemas")
    .doc("schema_1");

  await assertSucceeds(schemaRef.set(validSchemaPayload(ALICE_UID)));

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("schemas").get()
  );

  await assertSucceeds(
    schemaRef.update({
      seed: 99,
      lastGeneratedRows: 25000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    schemaRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject ghost field / @DocumentId 'id' inside document data
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("schema_2")
      .set(validSchemaPayload(ALICE_UID, { id: "schema_2" }))
  );

  await assertSucceeds(schemaRef.delete());
});

test("Owner can create, list, and delete generation runs; updates are forbidden", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const runRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("runs")
    .doc("run_1");

  await assertSucceeds(runRef.set(validRunPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
  await assertFails(runRef.update({ rowsGenerated: 999999 }));
  await assertSucceeds(runRef.delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("schema_1")
      .set(validSchemaPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("runs")
      .doc("run_1")
      .set(validRunPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("schemas").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("schema_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("schema_1")
      .update({ seed: 1, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
});

test("Schema validation rejects tampered future timestamps and out-of-bounds values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const futureDate = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("bad_ts")
      .set(validSchemaPayload(ALICE_UID, { createdAt: futureDate, updatedAt: futureDate }))
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("schemas")
      .doc("bad_pct")
      .set(validSchemaPayload(ALICE_UID, { edgeCaseRatePct: 90 }))
  );
});
