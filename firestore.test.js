const { describe, it, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-no-project";
const DATABASE_ID = "ai-studio-android-inkledge-8adaeb9e-91eb-487d-a3bd-cd66f66c5395";
const ALICE = "alice_uid_123";
const BOB = "bob_uid_456";

function parseEmulatorHost() {
  const raw = process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085";
  const [host, portStr] = raw.split(":");
  return { host, port: Number(portStr) };
}

function nowTs() {
  return new Date(Date.now() - 1000);
}

function futureTs() {
  return new Date(Date.now() + 3600 * 1000);
}

function validMetaPayload(ts = nowTs()) {
  return {
    schemaVersion: 5,
    borrowerCount: 1,
    loanCount: 1,
    installmentCount: 5,
    auditLogCount: 2,
    receiptCount: 1,
    currencyCode: "PHP",
    lastBackupAtMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validBorrowerPayload(ts = nowTs()) {
  return {
    fullName: "Juan Dela Cruz",
    phoneNumber: "09171234567",
    notes: "Good payer",
    archived: false,
    createdAtMillis: 1700000000000,
    updatedAtMillis: 1700000000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSplitLoanPayload(ts = nowTs(), overrides = {}) {
  return {
    borrowerId: "brw_1",
    borrowerName: "Juan Dela Cruz",
    principalCents: 1000000,
    interestType: "FLAT_MONTHLY",
    interestRateBps: 620,
    durationMonths: 5,
    frequency: "MONTHLY",
    biMonthlyRule: "NONE",
    disbursementDateIso: "2027-01-01",
    lateFeeType: "NONE",
    lateFeeValue: 0,
    totalInterestCents: 499900,
    totalPayableCents: 1499900,
    totalLateFeesCents: 0,
    totalPaidCents: 0,
    remainingBalanceCents: 1499900,
    installmentCount: 5,
    paidInstallmentCount: 0,
    nextDueDateIso: "2027-02-01",
    nextDueAmountCents: 299980,
    status: "ACTIVE",
    locked: false,
    fundingSource: "BILLEASE",
    nativeInterestType: "FLAT_MONTHLY",
    nativeInterestRateBps: 422,
    nativeInterestCents: 189900,
    myInterestCents: 310000,
    topUpSource: "MY_SAVINGS",
    topUpPrincipalCents: 100000,
    createdAtMillis: 1700000000000,
    updatedAtMillis: 1700000000000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validInstallmentPayload(ts = nowTs()) {
  return {
    loanId: "loan_split_1",
    sequenceNumber: 1,
    dueDateIso: "2027-02-01",
    expectedAmountCents: 299980,
    lateFeeCents: 0,
    paidAmountCents: 0,
    status: "PENDING",
    locked: false,
    createdAtMillis: 1700000000000,
    updatedAtMillis: 1700000000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validAuditLogPayload(ts = nowTs(), amountCents = 1000000) {
  return {
    loanId: "loan_split_1",
    borrowerName: "Juan Dela Cruz",
    actionType: amountCents < 0 ? "LOAN_DELETED" : "LOAN_CREATED",
    amountCents,
    summary: amountCents < 0 ? "Deleted loan entry" : "Split-funded loan issued",
    createdAtMillis: 1700000000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validReceiptPayload(ts = nowTs()) {
  return {
    receiptNumber: "SLG-20270101-ABCD",
    loanId: "loan_split_1",
    borrowerName: "Juan Dela Cruz",
    borrowerPhone: "09171234567",
    fundingSource: "BILLEASE",
    fundingSourceLabel: "BillEase",
    paymentMode: "INSTALLMENT",
    amountPaidCents: 299980,
    remainingBalanceAfterCents: 1199920,
    totalDueWithFeesCents: 1499900,
    totalPaidAfterCents: 299980,
    principalCents: 1000000,
    sourcePaybackCents: 1089900,
    myInterestCents: 310000,
    lateFeeSnapshotCents: 0,
    coveredInstallmentsSummary: "#01 · Paid in full",
    paidInstallmentsAfter: 1,
    totalInstallments: 5,
    note: "GCash ref 1234",
    createdAtMillis: 1700000000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

describe("Sledger Firestore Security Rules", () => {
  let testEnv;

  before(async () => {
    const { host, port } = parseEmulatorHost();
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host,
        port,
        databaseId: DATABASE_ID,
        rules: fs.readFileSync("firestore.rules", "utf8"),
      },
    });
  });

  after(async () => {
    if (testEnv) await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it("denies all unauthenticated reads and writes", async () => {
    const unauthDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(unauthDb.collection(`users/${ALICE}/loans`).get());
    await assertFails(unauthDb.doc(`users/${ALICE}/meta/latest`).set(validMetaPayload()));
    await assertFails(unauthDb.doc(`users/${ALICE}/borrowers/brw_1`).get());
  });

  it("allows owner to list empty and populated subcollections while blocking other users", async () => {
    const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
    const bobDb = testEnv.authenticatedContext(BOB).firestore();

    await assertSucceeds(aliceDb.collection(`users/${ALICE}/loans`).get());
    await assertSucceeds(aliceDb.collection(`users/${ALICE}/borrowers`).get());
    await assertSucceeds(aliceDb.collection(`users/${ALICE}/receipts`).get());

    await assertSucceeds(aliceDb.doc(`users/${ALICE}/loans/loan_split_1`).set(validSplitLoanPayload()));
    await assertSucceeds(aliceDb.collection(`users/${ALICE}/loans`).get());

    await assertFails(bobDb.collection(`users/${ALICE}/loans`).get());
    await assertFails(bobDb.doc(`users/${ALICE}/loans/loan_split_1`).get());
    await assertFails(bobDb.doc(`users/${ALICE}/loans/loan_split_1`).delete());
  });

  it("validates split-funding loans and rejects invalid topUpPrincipalCents >= principalCents", async () => {
    const aliceDb = testEnv.authenticatedContext(ALICE).firestore();

    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/loans/loan_split_1`).set(validSplitLoanPayload())
    );
    await assertFails(
      aliceDb.doc(`users/${ALICE}/loans/loan_bad_1`).set(
        validSplitLoanPayload(nowTs(), { topUpPrincipalCents: 1000000 })
      )
    );
    await assertFails(
      aliceDb.doc(`users/${ALICE}/loans/loan_bad_2`).set(
        validSplitLoanPayload(nowTs(), { topUpPrincipalCents: 1200000 })
      )
    );
    await assertFails(
      aliceDb.doc(`users/${ALICE}/loans/loan_ghost`).set({
        ...validSplitLoanPayload(),
        extraGhostField: "nope",
      })
    );
  });

  it("enforces immutable createdAt and rejects future timestamps on update", async () => {
    const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
    const createdAt = new Date(Date.now() - 10000);
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/meta/latest`).set(validMetaPayload(createdAt))
    );

    // Update omitting createdAt (merge) succeeds
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/meta/latest`).set(
        {
          loanCount: 2,
          updatedAt: nowTs(),
        },
        { merge: true }
      )
    );

    // Mutating createdAt fails
    await assertFails(
      aliceDb.doc(`users/${ALICE}/meta/latest`).update({
        createdAt: nowTs(),
        updatedAt: nowTs(),
      })
    );

    // Future updatedAt fails
    await assertFails(
      aliceDb.doc(`users/${ALICE}/meta/latest`).update({
        updatedAt: futureTs(),
      })
    );
  });

  it("allows borrower, installment, and signed auditLog entries (including negative loan deletion)", async () => {
    const aliceDb = testEnv.authenticatedContext(ALICE).firestore();

    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/borrowers/brw_1`).set(validBorrowerPayload())
    );
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/installments/loan_split_1_01`).set(validInstallmentPayload())
    );
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/auditLogs/log_create`).set(validAuditLogPayload(nowTs(), 1000000))
    );
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/auditLogs/log_delete`).set(validAuditLogPayload(nowTs(), -1000000))
    );
  });

  it("allows receipt metadata without proofImagePath and rejects proofImagePath in cloud", async () => {
    const aliceDb = testEnv.authenticatedContext(ALICE).firestore();

    await assertSucceeds(
      aliceDb.doc(`users/${ALICE}/receipts/rcpt_1`).set(validReceiptPayload())
    );
    await assertFails(
      aliceDb.doc(`users/${ALICE}/receipts/rcpt_bad`).set({
        ...validReceiptPayload(),
        proofImagePath: "/data/user/0/proof.jpg",
      })
    );
  });
});
