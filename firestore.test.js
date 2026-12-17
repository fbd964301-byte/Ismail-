const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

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

function buildValidProfile(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    fullName: "Amina Rahman",
    email: "amina@smartedu.example",
    studentCode: "STU-2026-1042",
    academicProgram: "Computer Science",
    gradeLevel: "Sophomore",
    dailyGoalMinutes: 60,
    streakDays: 1,
    totalStudyMinutes: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write student profiles, courses, or tasks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("students").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("students").doc(ALICE_UID).set(buildValidProfile(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("students").doc(ALICE_UID).collection("courses").get()
  );
  await assertFails(
    unauthDb.collection("students").doc(ALICE_UID).collection("studyTasks").get()
  );
});

test("Student can register profile, update profile & study metrics, and cannot mutate immutable fields or inject ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("students").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(buildValidProfile(ALICE_UID)));

  // Partial update: profile details
  await assertSucceeds(
    profileRef.update({
      fullName: "Amina R. Rahman",
      academicProgram: "Data Science",
      gradeLevel: "Junior",
      dailyGoalMinutes: 90,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: study session metrics
  await assertSucceeds(
    profileRef.update({
      totalStudyMinutes: 30,
      streakDays: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable field modification (email, createdAt)
  await assertFails(
    profileRef.update({
      email: "spoofed@example.com",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb
      .collection("students")
      .doc(ALICE_UID)
      .set({ ...buildValidProfile(ALICE_UID), isAdmin: true })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's profile, courses, or studyTasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("students").doc(ALICE_UID).set(buildValidProfile(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("courses")
      .doc("cs_201")
      .set({
        userId: ALICE_UID,
        title: "Algorithms & Data Structures",
        code: "CS 201",
        instructor: "Dr. Elena Vance",
        category: "STEM",
        progressPercent: 40,
        completedModules: 4,
        totalModules: 10,
        nextLessonTitle: "Balanced Search Trees",
        createdAt: new Date(Date.now() - 2000),
        updatedAt: new Date(Date.now() - 2000),
      })
  );

  await assertFails(bobDb.collection("students").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("students").doc(ALICE_UID).collection("courses").get()
  );
  await assertFails(
    bobDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("courses")
      .doc("cs_201")
      .update({ progressPercent: 100, updatedAt: new Date(Date.now() - 500) })
  );
});

test("Owner can list empty subcollections, create/update/delete courses and studyTasks with valid Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const coursesCol = aliceDb.collection("students").doc(ALICE_UID).collection("courses");
  const tasksCol = aliceDb.collection("students").doc(ALICE_UID).collection("studyTasks");

  // Empty list queries must succeed
  await assertSucceeds(coursesCol.get());
  await assertSucceeds(tasksCol.get());

  // Create course (no @DocumentId `id` field)
  await assertSucceeds(
    coursesCol.doc("course_1").set({
      userId: ALICE_UID,
      title: "Linear Algebra",
      code: "MATH 210",
      instructor: "Prof. Marcus Chen",
      category: "STEM",
      progressPercent: 25,
      completedModules: 2,
      totalModules: 8,
      nextLessonTitle: "Eigenvalues & Eigenvectors",
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Reject `@DocumentId` `id` field inside payload
  await assertFails(
    coursesCol.doc("course_bad").set({
      id: "course_bad",
      userId: ALICE_UID,
      title: "Bad Course",
      code: "BAD 101",
      instructor: "Nobody",
      category: "STEM",
      progressPercent: 0,
      completedModules: 0,
      totalModules: 4,
      nextLessonTitle: "Intro",
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Update course progress
  await assertSucceeds(
    coursesCol.doc("course_1").update({
      completedModules: 3,
      progressPercent: 38,
      nextLessonTitle: "Orthogonal Projections",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create & toggle study task
  await assertSucceeds(
    tasksCol.doc("task_1").set({
      userId: ALICE_UID,
      title: "Complete Graph Traversal Lab",
      courseCode: "CS 201",
      taskType: "Lab",
      dueLabel: "Tomorrow, 5:00 PM",
      estimatedMinutes: 45,
      completed: false,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    tasksCol.doc("task_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(tasksCol.doc("task_1").delete());
});
