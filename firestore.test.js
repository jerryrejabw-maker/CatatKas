const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/bills`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/category_rules`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/savings_goals`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/transactions/tx_1`).set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 25000,
      category: "Makan & Minum",
      note: "Kopi",
      paymentMethod: "QRIS",
      categorizationMode: "MANUAL",
      occurredAtMillis: Date.now(),
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can list empty subcollections and create/update/delete transactions matching Kotlin schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  // Empty collection list must succeed (no undefined resource.data errors)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/transactions`).get());

  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 45000,
      category: "Makan & Minum",
      note: "Kopi Kenangan",
      paymentMethod: "E-Wallet",
      categorizationMode: "AUTO",
      occurredAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).update({
      amount: 50000,
      note: "Kopi Kenangan + Roti",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost `id` field (@DocumentId guard)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_2`).set({
      id: "tx_2",
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 10000,
      category: "Lainnya",
      note: "Tes",
      paymentMethod: "Tunai",
      categorizationMode: "MANUAL",
      occurredAtMillis: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_3`).set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 10000,
      category: "Lainnya",
      note: "Tes",
      paymentMethod: "Tunai",
      categorizationMode: "MANUAL",
      occurredAtMillis: Date.now(),
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject negative/zero amount or immutable createdAt update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).update({
      amount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).delete());
});

test("Cross-user isolation blocks Bob from reading or writing Alice's financial data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(`users/${ALICE_UID}/transactions/alice_tx`).set({
      userId: ALICE_UID,
      type: "INCOME",
      amount: 5000000,
      category: "Gaji",
      note: "Gaji Bulanan",
      paymentMethod: "Transfer Bank",
      categorizationMode: "MANUAL",
      occurredAtMillis: Date.now(),
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/transactions/alice_tx`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/transactions/alice_tx`).update({
      amount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/transactions/alice_tx`).delete());
});

test("Bills, category_rules, and savings_goals enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Bill create without optional lastPaidAtMillis
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bills/bill_1`).set({
      userId: ALICE_UID,
      title: "Internet Fiber",
      amount: 350000,
      category: "Tagihan & Utilitas",
      nextDueMillis: Date.now() + 86400000,
      recurrence: "MONTHLY",
      paid: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mark bill paid with lastPaidAtMillis
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bills/bill_1`).update({
      paid: true,
      lastPaidAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Category rule
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/category_rules/rule_1`).set({
      userId: ALICE_UID,
      keyword: "gofood",
      type: "EXPENSE",
      category: "Makan & Minum",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Savings goal without optional customMonthlyCap
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/savings_goals/goal_makan`).set({
      userId: ALICE_UID,
      category: "Makan & Minum",
      targetReductionPercent: 15,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Savings goal reject > 90% reduction
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/savings_goals/goal_invalid`).set({
      userId: ALICE_UID,
      category: "Belanja",
      targetReductionPercent: 99,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Savings goal update: add customMonthlyCap, then remove customMonthlyCap via overwrite update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/savings_goals/goal_makan`).update({
      targetReductionPercent: 20,
      customMonthlyCap: 850000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/savings_goals/goal_makan`).set({
      userId: ALICE_UID,
      category: "Makan & Minum",
      targetReductionPercent: 25,
      createdAt: created,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from accessing Alice's bills, rules, and savings goals", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(`users/${ALICE_UID}/bills/bill_1`).set({
      userId: ALICE_UID,
      title: "Listrik PLN",
      amount: 300000,
      category: "Tagihan & Utilitas",
      nextDueMillis: Date.now() + 86400000,
      recurrence: "MONTHLY",
      paid: false,
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/category_rules/rule_kopi`).set({
      userId: ALICE_UID,
      keyword: "kopi",
      type: "EXPENSE",
      category: "Makan & Minum",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/savings_goals/goal_makan`).set({
      userId: ALICE_UID,
      category: "Makan & Minum",
      targetReductionPercent: 15,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/bills/bill_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/bills/bill_1`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/category_rules/rule_kopi`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/savings_goals/goal_makan`).get());
});

test("Couple invites support CODE and verified EMAIL while blocking unverified spoofing and unauthorized listing", async () => {
  const created = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobVerifiedDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const bobSpoofedDb = testEnv.authenticatedContext("spoof_999", {
    email: "bob@example.com",
    email_verified: false,
  }).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789", {
    email: "charlie@example.com",
    email_verified: true,
  }).firestore();

  // 1. Alice creates a 6-char CODE invite
  await assertSucceeds(
    aliceDb.doc("couple_invites/CK8X4M").set({
      inviterUid: ALICE_UID,
      inviterName: "Alice",
      mode: "CODE",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-existent code lookup returns cleanly (resource == null guard)
  await assertSucceeds(bobVerifiedDb.doc("couple_invites/NOPE99").get());
  // Bob can fetch exact CODE invite and accept it
  await assertSucceeds(bobVerifiedDb.doc("couple_invites/CK8X4M").get());
  // Unfiltered list on couple_invites must fail
  await assertFails(charlieDb.collection("couple_invites").get());

  // 2. Alice creates an EMAIL invite targeting bob@example.com
  await assertSucceeds(
    aliceDb.doc("couple_invites/inv_email_1").set({
      inviterUid: ALICE_UID,
      inviterName: "Alice",
      mode: "EMAIL",
      targetEmailLower: "bob@example.com",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unverified spoofed email MUST be rejected from reading or accepting
  await assertFails(bobSpoofedDb.doc("couple_invites/inv_email_1").get());
  await assertFails(
    bobSpoofedDb
      .collection("couple_invites")
      .where("mode", "==", "EMAIL")
      .where("targetEmailLower", "==", "bob@example.com")
      .get()
  );
  // Stranger Charlie cannot read Alice->Bob email invite
  await assertFails(charlieDb.doc("couple_invites/inv_email_1").get());

  // Verified Bob can list incoming email invites and accept
  await assertSucceeds(
    bobVerifiedDb
      .collection("couple_invites")
      .where("mode", "==", "EMAIL")
      .where("targetEmailLower", "==", "bob@example.com")
      .get()
  );
  await assertSucceeds(
    bobVerifiedDb.doc("couple_invites/inv_email_1").update({
      status: "ACCEPTED",
      acceptedByUid: BOB_UID,
      acceptedByName: "Bob",
      coupleId: "couple_ab_1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: once ACCEPTED, invite cannot be modified again
  await assertFails(
    aliceDb.doc("couple_invites/inv_email_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Couple read-only mirrors isolate private ledgers, allow partner reads, and block partner writes or stranger access", async () => {
  const created = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789").firestore();

  const members = [ALICE_UID, BOB_UID];
  const coupleId = "couple_alice_bob";

  // Create active couple link
  await assertSucceeds(
    bobDb.doc(`couples/${coupleId}`).set({
      memberUids: members,
      uid1: ALICE_UID,
      uid1Name: "Alice",
      uid2: BOB_UID,
      uid2Name: "Bob",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice writes her own privacy settings, monthly summary, and read-only shared entry
  await assertSucceeds(
    aliceDb.doc(`couples/${coupleId}/member_privacy/${ALICE_UID}`).set({
      ownerUid: ALICE_UID,
      coupleId,
      memberUids: members,
      displayName: "Alice",
      detailMode: "SUMMARY_AND_TRANSACTIONS",
      shareIncome: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`couples/${coupleId}/monthly_summaries/${ALICE_UID}_2026_11`).set({
      ownerUid: ALICE_UID,
      coupleId,
      memberUids: members,
      year: 2026,
      month: 11,
      totalExpense: 450000,
      totalIncome: 0,
      incomeShared: false,
      detailShared: true,
      transactionCount: 3,
      categoryTotals: { "Makan & Minum": 300000, Transportasi: 150000 },
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`couples/${coupleId}/shared_entries/${ALICE_UID}_tx_1`).set({
      ownerUid: ALICE_UID,
      coupleId,
      memberUids: members,
      sourceTxId: "tx_1",
      type: "EXPENSE",
      amount: 45000,
      category: "Makan & Minum",
      note: "Kopi",
      paymentMethod: "QRIS",
      occurredAtMillis: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob CAN read/list Alice's privacy, summaries, and shared entries (filtered by memberUids)
  await assertSucceeds(
    bobDb.collection("couples").where("memberUids", "array-contains", BOB_UID).where("status", "==", "ACTIVE").get()
  );
  await assertSucceeds(
    bobDb.collection(`couples/${coupleId}/member_privacy`).where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection(`couples/${coupleId}/monthly_summaries`).where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection(`couples/${coupleId}/shared_entries`).where("memberUids", "array-contains", BOB_UID).get()
  );

  // Bob CANNOT mutate or delete Alice's privacy, summaries, or shared entries (strictly read-only!)
  await assertFails(
    bobDb.doc(`couples/${coupleId}/member_privacy/${ALICE_UID}`).update({
      shareIncome: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.doc(`couples/${coupleId}/shared_entries/${ALICE_UID}_tx_1`).update({
      amount: 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.doc(`couples/${coupleId}/shared_entries/${ALICE_UID}_tx_1`).delete()
  );

  // Bob STILL CANNOT touch Alice's private /users/{ALICE_UID}/transactions
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).get());

  // Stranger Charlie CANNOT read, list unfiltered, or inject into the couple space
  await assertFails(charlieDb.doc(`couples/${coupleId}`).get());
  await assertFails(charlieDb.collection(`couples/${coupleId}/shared_entries`).get());
  await assertFails(charlieDb.doc(`couples/${coupleId}/shared_entries/${ALICE_UID}_tx_1`).get());
  await assertFails(
    charlieDb.doc(`couples/${coupleId}/shared_entries/charlie_inject`).set({
      ownerUid: "charlie_789",
      coupleId,
      memberUids: ["charlie_789", ALICE_UID],
      sourceTxId: "fake_tx",
      type: "EXPENSE",
      amount: 50000,
      category: "Lainnya",
      note: "Spoof",
      paymentMethod: "Tunai",
      occurredAtMillis: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  // Filtered query by charlie's own UID returns 0 documents (zero data leak)
  const charlieSnap = await assertSucceeds(
    charlieDb.collection(`couples/${coupleId}/shared_entries`).where("memberUids", "array-contains", "charlie_789").get()
  );
  assert.equal(charlieSnap.empty, true);

  // Either partner can unlink -> terminal UNLINKED state blocks further edits
  await assertSucceeds(
    aliceDb.doc(`couples/${coupleId}`).update({
      status: "UNLINKED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.doc(`couples/${coupleId}`).update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});


