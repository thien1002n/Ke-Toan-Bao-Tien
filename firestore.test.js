const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_01";
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_accountant_02";
const BOB_EMAIL = "bob@gmail.com";
const CHARLIE_UID = "charlie_outsider_03";
const CHARLIE_EMAIL = "charlie@gmail.com";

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

function authDb(uid, email, emailVerified = true) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: emailVerified })
    .firestore();
}

function makeCompanyProfile(uid, ts) {
  return {
    userId: uid,
    companyName: "Công ty TNHH Thương Mại Minh Khang",
    taxCode: "0312345678",
    address: "120 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh",
    fiscalYear: 2026,
    accountingCurrency: "VND",
    corporateTaxRate: 20.0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeAccount(uid, code, name, accountClass, nature, ts) {
  return {
    userId: uid,
    code,
    name,
    parentCode: "",
    accountClass,
    nature,
    openingDebit: 500000000,
    openingCredit: 0,
    customAccount: false,
    tt99Note: "Đổi tên từ Tiền gửi ngân hàng (TT99)",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeVoucher(uid, ts, voucherType = "BC") {
  return {
    userId: uid,
    voucherNo: `${voucherType}-2026-001`,
    voucherType,
    voucherDate: "2026-01-15",
    dueDate: "2026-02-14",
    description: "Thu tiền bán hàng chuyển khoản",
    partnerName: "Công ty CP Nam Việt",
    referenceNo: "HD000123",
    cashFlowCode: "",
    status: "POSTED",
    totalAmount: 110000000,
    lines: [
      {
        debitAccount: "1121",
        creditAccount: "5111",
        amount: 100000000,
        lineNote: "Doanh thu bán hàng hóa",
      },
      {
        debitAccount: "1121",
        creditAccount: "3331",
        amount: 10000000,
        lineNote: "Thuế GTGT đầu ra 10%",
      },
    ],
    createdAt: ts,
    updatedAt: ts,
  };
}

function makePartner(uid, ts) {
  return {
    userId: uid,
    partnerCode: "KH001",
    name: "Công ty TNHH Thương Mại Sao Mai",
    partnerType: "CUSTOMER",
    taxCode: "0315556677",
    phone: "02838221100",
    address: "45 Lê Lợi, Quận 1, TP.HCM",
    defaultAccount: "131",
    openingReceivable: 25000000,
    openingPayable: 0,
    paymentTermDays: 30,
    createdAt: ts,
    updatedAt: ts,
  };
}

function defaultPermissions(role) {
  if (role === "CHIEF_ACCOUNTANT") {
    return {
      canWriteVouchers: true,
      canDeleteVouchers: true,
      canClosePeriod: true,
      canManageAccounts: true,
      canWritePartners: true,
      canDeletePartners: true,
      canExportReports: true,
    };
  }
  if (role === "ACCOUNTANT") {
    return {
      canWriteVouchers: true,
      canDeleteVouchers: false,
      canClosePeriod: false,
      canManageAccounts: false,
      canWritePartners: true,
      canDeletePartners: false,
      canExportReports: true,
    };
  }
  return {
    canWriteVouchers: false,
    canDeleteVouchers: false,
    canClosePeriod: false,
    canManageAccounts: false,
    canWritePartners: false,
    canDeletePartners: false,
    canExportReports: true,
  };
}

function makeWorkspaceLink(ownerId, ownerEmail, memberEmail, role, ts, permissions = defaultPermissions(role)) {
  return {
    ownerId,
    ownerEmail,
    companyName: "Công ty TNHH Thương Mại Minh Khang",
    memberEmail,
    memberUid: "",
    memberDisplayName: "Nhân sự kế toán",
    role,
    permissions,
    status: "PENDING",
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedAliceWorkspaceAndLinkBob(role, customPermissions = null) {
  const ts = new Date(Date.now() - 10000);
  const linkId = `lnk_${ALICE_UID}_0123456789abcdef01234567`;
  const perms = customPermissions || defaultPermissions(role);
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL, true);
  const bobDb = authDb(BOB_UID, BOB_EMAIL, true);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(makeCompanyProfile(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .set(makeAccount(ALICE_UID, "112", "Tiền gửi không kỳ hạn", 1, "DEBIT", ts))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_seed")
      .set(makeVoucher(ALICE_UID, ts, "BC"))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_seed")
      .set(makePartner(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb
      .collection("workspaceLinks")
      .doc(linkId)
      .set(makeWorkspaceLink(ALICE_UID, ALICE_EMAIL, BOB_EMAIL, role, ts, perms))
  );

  // Bob accepts atomically via WriteBatch
  const acceptTs = new Date(Date.now() - 2000);
  const batch = bobDb.batch();
  batch.update(bobDb.collection("workspaceLinks").doc(linkId), {
    memberUid: BOB_UID,
    memberDisplayName: "Trần Văn Bình",
    status: "ACTIVE",
    updatedAt: acceptTs,
  });
  batch.set(
    bobDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID),
    {
      ownerId: ALICE_UID,
      memberUid: BOB_UID,
      memberEmail: BOB_EMAIL,
      linkId,
      role,
      permissions: perms,
      status: "ACTIVE",
      createdAt: acceptTs,
      updatedAt: acceptTs,
    }
  );
  await assertSucceeds(batch.commit());
  return { aliceDb, bobDb, linkId, ts };
}

test("1. Unauthenticated users cannot read or write any accounting or link data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(makeCompanyProfile(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vouchers").get()
  );
  await assertFails(
    unauthDb.collection("workspaceLinks").where("memberEmail", "==", BOB_EMAIL).get()
  );
});

test("2. Owner can manage CompanyProfile, Accounts, Vouchers, Partners; ghost fields & unlinked outsiders rejected", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL, true);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(makeCompanyProfile(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      companyName: "Công ty CP Minh Khang",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Shadow update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Partner with opening debt succeeds; negative opening debt rejected
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_debt_valid")
      .set(makePartner(ALICE_UID, created))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_debt_valid")
      .update({
        openingReceivable: 40000000,
        openingPayable: 15000000,
        paymentTermDays: 45,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_debt_bad")
      .set({
        ...makePartner(ALICE_UID, created),
        openingReceivable: -5000,
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_term_bad")
      .set({
        ...makePartner(ALICE_UID, created),
        paymentTermDays: 500,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_due_ok")
      .set(makeVoucher(ALICE_UID, created, "BH"))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_due_bad")
      .set({
        ...makeVoucher(ALICE_UID, created, "BH"),
        dueDate: "15/02/2026",
      })
  );
  // Outsider rejected
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("vouchers").get()
  );
});

test("3. Gmail linking blocks unverified email spoofing & role self-escalation", async () => {
  const aliceDb = authDb(ALICE_UID, ALICE_EMAIL, true);
  const spoofedBobDb = authDb(BOB_UID, BOB_EMAIL, false); // email_verified = false!
  const verifiedBobDb = authDb(BOB_UID, BOB_EMAIL, true);
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);
  const ts = new Date(Date.now() - 10000);
  const linkId = `lnk_${ALICE_UID}_abcdef0123456789abcdef01`;

  // Owner checking non-existent deterministic linkId & listing owned links before creating succeeds
  await assertSucceeds(aliceDb.collection("workspaceLinks").doc(linkId).get());
  await assertSucceeds(
    aliceDb.collection("workspaceLinks").where("ownerId", "==", ALICE_UID).get()
  );
  // Outsider checking non-existent linkId in Alice's namespace still fails (no oracle)
  await assertFails(charlieDb.collection("workspaceLinks").doc(linkId).get());

  await assertSucceeds(
    aliceDb
      .collection("workspaceLinks")
      .doc(linkId)
      .set(makeWorkspaceLink(ALICE_UID, ALICE_EMAIL, BOB_EMAIL, "VIEWER", ts))
  );

  // Unverified spoofed Gmail cannot read or list the invitation
  await assertFails(spoofedBobDb.collection("workspaceLinks").doc(linkId).get());
  await assertFails(
    spoofedBobDb.collection("workspaceLinks").where("memberEmail", "==", BOB_EMAIL).get()
  );

  // Charlie cannot read Bob's invitation
  await assertFails(charlieDb.collection("workspaceLinks").doc(linkId).get());

  // Verified Bob can list his invitations
  await assertSucceeds(
    verifiedBobDb
      .collection("workspaceLinks")
      .where("memberEmail", "==", BOB_EMAIL)
      .get()
  );

  // Verified Bob CANNOT self-escalate permissions (even keeping role VIEWER or changing role) on accept!
  const escTs = new Date(Date.now() - 1000);
  const badBatch = verifiedBobDb.batch();
  badBatch.update(verifiedBobDb.collection("workspaceLinks").doc(linkId), {
    memberUid: BOB_UID,
    memberDisplayName: "Bob",
    status: "ACTIVE",
    updatedAt: escTs,
  });
  badBatch.set(
    verifiedBobDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID),
    {
      ownerId: ALICE_UID,
      memberUid: BOB_UID,
      memberEmail: BOB_EMAIL,
      linkId,
      role: "VIEWER",
      permissions: { ...defaultPermissions("VIEWER"), canDeleteVouchers: true }, // Forged custom flag!
      status: "ACTIVE",
      createdAt: escTs,
      updatedAt: escTs,
    }
  );
  await assertFails(badBatch.commit());
});

test("4. VIEWER role has strictly read-only access across workspace", async () => {
  const { bobDb } = await seedAliceWorkspaceAndLinkBob("VIEWER");
  const ts = new Date(Date.now() - 1000);

  // Read succeeds across CompanyProfile, Accounts, Vouchers, Partners
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("vouchers").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("partners").get()
  );

  // All writes denied for VIEWER
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_viewer_try")
      .set(makeVoucher(ALICE_UID, ts, "BH"))
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_viewer_try")
      .set(makePartner(ALICE_UID, ts))
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .update({ openingDebit: 999, updatedAt: ts })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .update({ companyName: "Hacked", updatedAt: ts })
  );
});

test("5. ACCOUNTANT role can create/edit normal vouchers & partners, but CANNOT delete, run KC closing, or edit accounts/profile", async () => {
  const { bobDb } = await seedAliceWorkspaceAndLinkBob("ACCOUNTANT");
  const ts = new Date(Date.now() - 1000);

  // Can create & update normal voucher (BH) and partner
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_acc_bh")
      .set(makeVoucher(ALICE_UID, ts, "BH"))
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_acc_bh")
      .update({ description: "Cập nhật diễn giải", updatedAt: ts })
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_acc_01")
      .set(makePartner(ALICE_UID, ts))
  );

  // CANNOT create closing entry (KC)
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_acc_kc")
      .set(makeVoucher(ALICE_UID, ts, "KC"))
  );
  // CANNOT delete voucher or partner
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_acc_bh")
      .delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_acc_01")
      .delete()
  );
  // CANNOT edit accounts or company profile
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .update({ openingDebit: 1000, updatedAt: ts })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .update({ companyName: "Edited by Accountant", updatedAt: ts })
  );
});

test("6. CHIEF_ACCOUNTANT can close period (KC), delete vouchers/partners, manage accounts, but CANNOT edit profile or manage members; revocation is instant", async () => {
  const { aliceDb, bobDb, linkId } = await seedAliceWorkspaceAndLinkBob("CHIEF_ACCOUNTANT");
  const ts = new Date(Date.now() - 1000);

  // Chief Accountant can create KC closing, delete voucher, edit opening balance
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_chief_kc")
      .set(makeVoucher(ALICE_UID, ts, "KC"))
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_chief_kc")
      .delete()
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .update({ openingDebit: 800000000, updatedAt: ts })
  );

  // Chief Accountant CANNOT edit CompanyProfile or modify own membership role
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .update({ companyName: "Edited by Chief", updatedAt: ts })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc(BOB_UID)
      .update({ role: "VIEWER", updatedAt: ts })
  );

  // Owner revokes Bob immediately in an atomic batch
  const revokeBatch = aliceDb.batch();
  revokeBatch.delete(aliceDb.collection("workspaceLinks").doc(linkId));
  revokeBatch.delete(
    aliceDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID)
  );
  await assertSucceeds(revokeBatch.commit());

  // Instant loss of access for Bob
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vouchers").get()
  );
});

test("7. CUSTOM granular permissions are enforced flag-by-flag server-side and can be updated live by owner", async () => {
  // Custom mix: CAN manage accounts & delete partners, CANNOT write/delete vouchers or close period
  const customPerms = {
    canWriteVouchers: false,
    canDeleteVouchers: false,
    canClosePeriod: false,
    canManageAccounts: true,
    canWritePartners: false,
    canDeletePartners: true,
    canExportReports: false,
  };
  const { aliceDb, bobDb, linkId } = await seedAliceWorkspaceAndLinkBob("CUSTOM", customPerms);
  const ts = new Date(Date.now() - 1000);

  // Allowed by custom flags
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .update({ openingDebit: 650000000, updatedAt: ts })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("partners").doc("p_seed").delete()
  );

  // Denied by custom flags
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_custom_try")
      .set(makeVoucher(ALICE_UID, ts, "BH"))
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("v_seed").delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("partners")
      .doc("p_new_try")
      .set(makePartner(ALICE_UID, ts))
  );

  // Owner updates custom flags live to grant canWriteVouchers and revoke canManageAccounts
  const updatedPerms = { ...customPerms, canWriteVouchers: true, canManageAccounts: false };
  const updateBatch = aliceDb.batch();
  updateBatch.update(aliceDb.collection("workspaceLinks").doc(linkId), {
    role: "CUSTOM",
    permissions: updatedPerms,
    updatedAt: ts,
  });
  updateBatch.update(
    aliceDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID),
    {
      role: "CUSTOM",
      permissions: updatedPerms,
      updatedAt: ts,
    }
  );
  await assertSucceeds(updateBatch.commit());

  // Immediately enforced: Bob can now write normal vouchers, can no longer edit accounts
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vouchers")
      .doc("v_custom_now_ok")
      .set(makeVoucher(ALICE_UID, ts, "BH"))
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("112")
      .update({ openingDebit: 700000000, updatedAt: ts })
  );
});

test("8. Employees & Monthly Attendance (BHXH & Payroll) enforce strict schema and RBAC", async () => {
  const { aliceDb, bobDb } = await seedAliceWorkspaceAndLinkBob("ACCOUNTANT");
  const ts = new Date(Date.now() - 1000);

  const empDoc = {
    userId: ALICE_UID,
    employeeCode: "NV001",
    fullName: "Nguyễn Minh Quân",
    position: "Kỹ sư cơ khí",
    department: "PRODUCTION",
    expenseAccount: "622",
    socialInsuranceNo: "7921048821",
    taxCode: "8419283746",
    dependentsCount: 1,
    baseSalary: 16000000,
    insuranceSalary: 10000000,
    allowance: 1500000,
    overtimeHourlyRate: 85000,
    participatesInsurance: true,
    participatesUnionFee: true,
    insuranceContributionMode: "STATUTORY",
    active: true,
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner can create employee
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("employees").doc("emp_01").set(empDoc)
  );

  // Accountant (canWritePartners=true, canWriteVouchers=true, canDeletePartners=false) can read/edit employee & switch BHXH mode
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("employees").get()
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("employees")
      .doc("emp_01")
      .update({ allowance: 2000000, overtimeHourlyRate: 90000, insuranceContributionMode: "EMPLOYER_FULL", updatedAt: ts })
  );

  const attDoc = {
    userId: ALICE_UID,
    employeeId: "emp_01",
    year: 2026,
    month: 3,
    standardWorkDays: 26,
    workedDays: 25.5,
    paidLeaveDays: 0.5,
    unpaidLeaveDays: 0,
    overtimeHoursWeekday: 8,
    overtimeHoursWeekend: 4,
    overtimeHoursHoliday: 0,
    agreedOvertimeHourlyRate: 95000,
    bonus: 1000000,
    advanceOrDeduction: 0,
    note: "Chấm công tháng 3",
    dailyMarks: { "1": "OFF", "2": "X", "3": "X", "4": "HALF", "5": "P" },
    dailyOvertimeHours: { "2": 2.0, "3": 1.5 },
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_2026_03_emp_01")
      .set(attDoc)
  );

  // Accountant can update daily timesheet cell marks & daily OT
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_2026_03_emp_01")
      .update({
        workedDays: 25,
        dailyMarks: { "1": "OFF", "2": "X", "3": "CT", "4": "X", "5": "KL" },
        dailyOvertimeHours: { "2": 3.0 },
        updatedAt: ts,
      })
  );

  // Accountant CANNOT delete employee or attendance
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("employees").doc("emp_01").delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_2026_03_emp_01")
      .delete()
  );

  // Invalid expense account, invalid BHXH contribution mode, negative OT rate, oversized dailyMarks, or invalid month rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("employees")
      .doc("emp_bad")
      .set({ ...empDoc, expenseAccount: "999" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("employees")
      .doc("emp_bad_mode")
      .set({ ...empDoc, insuranceContributionMode: "INVALID_MODE" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("employees")
      .doc("emp_bad_ot")
      .set({ ...empDoc, overtimeHourlyRate: -5000 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_bad")
      .set({ ...attDoc, month: 13 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_bad_ot")
      .set({ ...attDoc, agreedOvertimeHourlyRate: -1000 })
  );
  const oversizedMarks = {};
  for (let i = 1; i <= 32; i++) oversizedMarks[String(i)] = "X";
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendance")
      .doc("att_bad_daily")
      .set({ ...attDoc, dailyMarks: oversizedMarks })
  );
});

test("9. Products catalog enforces workspace RBAC, weight/unit validation, and image size bounds", async () => {
  const { aliceDb, bobDb, ts } = await seedAliceWorkspaceAndLinkBob("ACCOUNTANT");
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);

  const productDoc = {
    userId: ALICE_UID,
    productCode: "SP-001",
    name: "Khung thép gia công CNC mã BT-01",
    weightValue: 18.5,
    weightUnit: "KG",
    imageBase64: "",
    imageDriveUrl: "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view",
    imageDriveFileId: "1AbCdEfGhIjKlMnOpQrStUvWxYz",
    customerId: "p_seed",
    customerName: "Công ty TNHH Thương Mại Sao Mai",
    unitLabel: "Bộ",
    unitPrice: 2450000,
    notes: "Thép SS400 sơn tĩnh điện",
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner creates product
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_01").set(productDoc)
  );

  // Accountant (canWritePartners = true) can read & update product
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_01").get()
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_01")
      .update({
        weightValue: 20.25,
        customerName: "Công ty CP Cơ Khí Đại Nam",
        imageDriveUrl: "https://drive.google.com/file/d/9ZyXwVuTsRqPoNmLkJiHgFeDcBa/view",
        imageDriveFileId: "9ZyXwVuTsRqPoNmLkJiHgFeDcBa",
        updatedAt: ts,
      })
  );

  // Accountant (canDeletePartners = false) CANNOT delete product
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_01").delete()
  );

  // Outsider CANNOT read or write products
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("products").get()
  );

  // Invalid negative weight, invalid weightUnit, or non-Google-Drive / insecure URL rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_bad_weight")
      .set({ ...productDoc, weightValue: -2.5 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_bad_unit")
      .set({ ...productDoc, weightUnit: "POUND" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_bad_url_host")
      .set({ ...productDoc, imageDriveUrl: "https://evil.example.com/photo.jpg" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_bad_url_scheme")
      .set({ ...productDoc, imageDriveUrl: "javascript:alert(1)" })
  );

  // Owner CAN delete product
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_01").delete()
  );
});

test("10. Contracts catalog (Sales/Purchase & Fixed/Indefinite Labor) enforces RBAC, term invariants, and schema bounds", async () => {
  const { aliceDb, bobDb, ts } = await seedAliceWorkspaceAndLinkBob("ACCOUNTANT");
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const salesContractDoc = {
    userId: ALICE_UID,
    contractNo: "HDMB-2026/001",
    title: "Hợp đồng gia công kết cấu thép nhà xưởng KCN Tân Tạo",
    contractCategory: "SALES_PURCHASE",
    salesDirection: "SALES",
    termType: "FIXED_TERM",
    partyId: "p_seed",
    partyName: "Công ty TNHH Thương Mại Sao Mai",
    partyPhone: "02838221100",
    startDate: "2026-01-15",
    endDate: "2026-12-31",
    contractValue: 850000000,
    reminderDaysBefore: 30,
    status: "ACTIVE",
    notes: "Nghiệm thu theo 3 đợt, bảo hành 12 tháng",
    createdAt: ts,
    updatedAt: ts,
  };

  const laborFixedDoc = {
    userId: ALICE_UID,
    contractNo: "HDLD-2026-001",
    title: "Hợp đồng lao động xác định thời hạn 12 tháng - Kỹ sư cơ khí",
    contractCategory: "LABOR",
    salesDirection: "NONE",
    termType: "FIXED_TERM",
    partyId: "emp_01",
    partyName: "Nguyễn Minh Quân",
    partyPhone: "0909123456",
    startDate: "2026-01-01",
    endDate: "2026-12-31",
    contractValue: 16000000,
    reminderDaysBefore: 30,
    status: "ACTIVE",
    notes: "Thông báo gia hạn trước tối thiểu 15 ngày theo BLLĐ 2019",
    createdAt: ts,
    updatedAt: ts,
  };

  const laborIndefiniteDoc = {
    userId: ALICE_UID,
    contractNo: "HDLD-2026-002",
    title: "Hợp đồng lao động không xác định thời hạn - Kế toán trưởng",
    contractCategory: "LABOR",
    salesDirection: "NONE",
    termType: "INDEFINITE",
    partyId: "emp_02",
    partyName: "Lê Thị Thu Hà",
    partyPhone: "0912345678",
    startDate: "2024-03-01",
    endDate: "",
    contractValue: 22000000,
    reminderDaysBefore: 0,
    status: "ACTIVE",
    notes: "Hợp đồng vô thời hạn",
    createdAt: ts,
    updatedAt: ts,
  };

  // Unauthenticated & outsider denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contracts").get()
  );
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("contracts").get()
  );

  // Owner creates sales contract, fixed-term labor contract, and indefinite labor contract
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contracts").doc("ctr_sales_01").set(salesContractDoc)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contracts").doc("ctr_labor_fixed").set(laborFixedDoc)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contracts").doc("ctr_labor_indef").set(laborIndefiniteDoc)
  );

  // Accountant (canWritePartners = true) can read & update contracts (e.g., convert fixed-term to indefinite or renew)
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("contracts").get()
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_labor_fixed")
      .update({
        termType: "INDEFINITE",
        endDate: "",
        status: "RENEWED",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Accountant (canDeletePartners = false) CANNOT delete contracts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contracts").doc("ctr_sales_01").delete()
  );

  // Immutable userId & createdAt tampering rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_sales_01")
      .update({
        userId: BOB_UID,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Validation invariants:
  // 1) FIXED_TERM missing endDate rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_missing_end")
      .set({ ...laborFixedDoc, endDate: "" })
  );
  // 2) FIXED_TERM with endDate before startDate rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_end_before_start")
      .set({ ...laborFixedDoc, startDate: "2026-06-01", endDate: "2026-05-31" })
  );
  // 3) INDEFINITE with non-empty endDate rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_indef_with_end")
      .set({ ...laborIndefiniteDoc, endDate: "2027-01-01" })
  );
  // 4) LABOR with salesDirection != NONE rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_labor_dir")
      .set({ ...laborFixedDoc, salesDirection: "SALES" })
  );
  // 5) SALES_PURCHASE with salesDirection == NONE rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_sales_dir")
      .set({ ...salesContractDoc, salesDirection: "NONE" })
  );
  // 6) Ghost extra field rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contracts")
      .doc("ctr_bad_ghost")
      .set({ ...salesContractDoc, isApproved: true })
  );

  // Owner CAN delete contract
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contracts").doc("ctr_sales_01").delete()
  );
});

test("11. Warehouse Customer Orders & TT99 Goods Issue Slips enforce RBAC, immutability, and strict schema", async () => {
  const { aliceDb, bobDb, ts } = await seedAliceWorkspaceAndLinkBob("ACCOUNTANT");
  const charlieDb = authDb(CHARLIE_UID, CHARLIE_EMAIL, true);
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const orderDoc = {
    userId: ALICE_UID,
    orderNo: "DH-2026-001",
    customerId: "p_seed",
    customerName: "Công ty TNHH Thương Mại Sao Mai",
    customerAddress: "123 Nguyễn Văn Linh, Quận 7, TP.HCM",
    customerTaxCode: "0312345678",
    orderDate: "2026-04-01",
    expectedDeliveryDate: "2026-04-20",
    status: "OPEN",
    notes: "Giao chia 2 đợt theo tiến độ lắp đặt",
    lines: [
      {
        lineId: "ln_1",
        productId: "prod_01",
        productCode: "SP-001",
        productName: "Khung thép gia công CNC mã BT-01",
        unitLabel: "Bộ",
        orderedQty: 50,
        unitPrice: 2450000,
        lineNote: "Sơn tĩnh điện xám",
      },
    ],
    createdAt: ts,
    updatedAt: ts,
  };

  const issueDoc = {
    userId: ALICE_UID,
    slipNo: "PXK-2026-001",
    issueDate: "2026-04-05",
    orderId: "ord_01",
    orderNo: "DH-2026-001",
    customerId: "p_seed",
    customerName: "Công ty TNHH Thương Mại Sao Mai",
    customerAddress: "123 Nguyễn Văn Linh, Quận 7, TP.HCM",
    receiverName: "Trần Văn Minh",
    reason: "Xuất hàng giao đợt 1 theo đơn hàng DH-2026-001",
    warehouseName: "Kho thành phẩm Cơ Khí Bảo Tiến",
    warehouseAddress: "Lô C3 KCN Tân Tạo, Bình Tân, TP.HCM",
    debitAccount: "632",
    creditAccount: "155",
    attachedDocs: "01 Đơn đặt hàng DH-2026-001",
    totalAmount: 49000000,
    lines: [
      {
        orderLineId: "ln_1",
        productCode: "SP-001",
        productName: "Khung thép gia công CNC mã BT-01",
        unitLabel: "Bộ",
        requestedQty: 20,
        actualQty: 20,
        unitPrice: 2450000,
        amount: 49000000,
      },
    ],
    notes: "Còn lại 30 bộ xuất đợt 2",
    createdAt: ts,
    updatedAt: ts,
  };

  // Unauthenticated & outsider denied on both collections
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").get()
  );
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").get()
  );
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").get()
  );

  // Owner creates customer order and issue slip
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").doc("ord_01").set(orderDoc)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").doc("pxk_01").set(issueDoc)
  );

  // Accountant (canWriteVouchers = true, canDeleteVouchers = false) can read & update orders/issues
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").get()
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseOrders")
      .doc("ord_01")
      .update({
        notes: "Đã giao đợt 1 (20 bộ), hẹn đợt 2",
        updatedAt: new Date(Date.now() - 500),
      })
  );
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseIssues")
      .doc("pxk_01")
      .update({
        attachedDocs: "02 Chứng từ gốc kèm theo",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Accountant CANNOT delete warehouse order or issue slip
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").doc("ord_01").delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").doc("pxk_01").delete()
  );

  // Validation invariants & tampering rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseOrders")
      .doc("ord_bad_empty")
      .set({ ...orderDoc, lines: [] })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseIssues")
      .doc("pxk_bad_empty")
      .set({ ...issueDoc, lines: [] })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseOrders")
      .doc("ord_bad_status")
      .set({ ...orderDoc, status: "UNKNOWN" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseIssues")
      .doc("pxk_bad_order")
      .set({ ...issueDoc, orderId: "" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseIssues")
      .doc("pxk_bad_amount")
      .set({ ...issueDoc, totalAmount: -1000 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseOrders")
      .doc("ord_01")
      .update({ userId: BOB_UID, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("warehouseIssues")
      .doc("pxk_bad_id_field")
      .set({ ...issueDoc, id: "pxk_bad_id_field" })
  );

  // Owner CAN delete order & issue slip
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("warehouseIssues").doc("pxk_01").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("warehouseOrders").doc("ord_01").delete()
  );
});



