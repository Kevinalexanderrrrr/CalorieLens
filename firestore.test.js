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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice Rivera",
    dailyCalorieGoal: 2100,
    proteinGoalG: 140,
    carbsGoalG: 220,
    fatGoalG: 70,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMeal(uid, ts) {
  return {
    userId: uid,
    name: "Seared Salmon Quinoa Bowl",
    mealType: "lunch",
    dateKey: "2026-12-21",
    servingSize: "1 bowl (~420g)",
    portionMultiplier: 1.0,
    calories: 640,
    proteinG: 42.5,
    carbsG: 54.0,
    fatG: 26.5,
    fiberG: 9.0,
    sugarG: 6.5,
    sodiumMg: 480,
    healthScore: 9,
    confidence: "high",
    notes: "Balanced protein and omega-3 rich meal with complex carbs.",
    items: [
      {
        name: "Seared salmon fillet",
        portion: "140g",
        calories: 290,
        proteinG: 31.0,
        carbsG: 0.0,
        fatG: 17.5,
      },
      {
        name: "Cooked quinoa",
        portion: "150g",
        calories: 180,
        proteinG: 6.5,
        carbsG: 32.0,
        fatG: 2.8,
      },
    ],
    localImageName: "meal_salmon_01.jpg",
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

test("Unauthenticated users cannot read or write profiles or meals", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("meals").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").set(validMeal(ALICE_UID, ts))
  );
});

test("Owner can create, read, and partially update UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyCalorieGoal: 1950,
      proteinGoalG: 150,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing /users is denied
  await assertFails(aliceDb.collection("users").get());

  // Tampered createdAt or extra ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list (including empty), filter by dateKey, update, and delete MealLog", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Empty subcollection list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("meals").get());

  // Valid create with optional fields omitted succeeds
  const mealNoOpt = validMeal(ALICE_UID, ts);
  delete mealNoOpt.notes;
  delete mealNoOpt.localImageName;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_no_opt").set(mealNoOpt)
  );

  // Full create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").set(validMeal(ALICE_UID, ts))
  );

  // Filtered dateKey query succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").where("dateKey", "==", "2026-12-21").get()
  );

  // Partial portion adjustment succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").update({
      portionMultiplier: 1.5,
      calories: 960,
      proteinG: 63.8,
      carbsG: 81.0,
      fatG: 39.8,
      fiberG: 13.5,
      sugarG: 9.8,
      sodiumMg: 720,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_no_opt").delete());
});

test("Rejects invalid MealLog payloads, @DocumentId id key, future timestamp, and oversized arrays", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Extra id key forbidden
  const withId = { ...validMeal(ALICE_UID, ts), id: "meal_bad" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_bad").set(withId)
  );

  // Future timestamp forbidden
  const futureTs = new Date(Date.now() + 60000);
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_future").set(validMeal(ALICE_UID, futureTs))
  );

  // Invalid mealType enum
  const badEnum = { ...validMeal(ALICE_UID, ts), mealType: "midnight_feast" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_enum").set(badEnum)
  );

  // Out of bounds calories
  const badCalories = { ...validMeal(ALICE_UID, ts), calories: 99999 };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_cal").set(badCalories)
  );

  // Spoofed userId
  const spoofed = validMeal(BOB_UID, ts);
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_spoof").set(spoofed)
  );

  // Oversized items array (> 20)
  const manyItems = Array.from({ length: 21 }, (_, i) => ({
    name: `Item ${i}`,
    portion: "10g",
    calories: 10,
    proteinG: 1,
    carbsG: 1,
    fatG: 0,
  }));
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_big").set({
      ...validMeal(ALICE_UID, ts),
      items: manyItems,
    })
  );
});

test("Cross-user isolation prevents Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const ts = new Date(Date.now() - 5000);
    await adminDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts));
    await adminDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").set(validMeal(ALICE_UID, ts));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ dailyCalorieGoal: 1200 }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("meals").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("meals").doc("meal_1").delete());
});
