package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToLong

class StudentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeStudentProfile(userId: String): Flow<StudentProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "students/$userId"
        emitAll(
            db.collection("students").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            StudentProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    logStreamErrorIfActiveUser(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeCourses(userId: String): Flow<List<Course>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "students/$userId/courses"
        emitAll(
            db.collection("students").document(userId).collection("courses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Course::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeStudyTasks(userId: String): Flow<List<StudyTask>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "students/$userId/studyTasks"
        emitAll(
            db.collection("students").document(userId).collection("studyTasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<StudyTask> { it.completed }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActiveUser(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun registerStudentProfile(
        fullName: String,
        email: String,
        studentCode: String,
        academicProgram: String,
        gradeLevel: String,
        dailyGoalMinutes: Long,
        includeStarterCurriculum: Boolean
    ): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim()
            val cleanEmail = email.trim()
            val cleanCode = studentCode.trim()
            val cleanProgram = academicProgram.trim()
            val cleanGrade = gradeLevel.trim()

            require(cleanName.length in 2..80) { "Full name must be between 2 and 80 characters." }
            require(cleanEmail.length in 3..120) { "Valid email is required." }
            require(cleanCode.length in 3..32) { "Student ID code must be between 3 and 32 characters." }
            require(cleanProgram.length in 2..60) { "Academic program must be 2 to 60 characters." }
            require(cleanGrade.length in 2..40) { "Grade level must be 2 to 40 characters." }
            val clampedGoal = dailyGoalMinutes.coerceIn(15L, 480L)

            val studentDocRef = db.collection("students").document(uid)
            docPath = studentDocRef.path

            val batch = db.batch()
            val profilePayload = mapOf(
                "userId" to uid,
                "fullName" to cleanName,
                "email" to cleanEmail,
                "studentCode" to cleanCode,
                "academicProgram" to cleanProgram,
                "gradeLevel" to cleanGrade,
                "dailyGoalMinutes" to clampedGoal,
                "streakDays" to 1L,
                "totalStudyMinutes" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(studentDocRef, profilePayload)

            if (includeStarterCurriculum) {
                val starterCourses = starterCoursesForProgram(cleanProgram)
                starterCourses.forEach { course ->
                    val courseRef = studentDocRef.collection("courses").document()
                    batch.set(
                        courseRef,
                        mapOf(
                            "userId" to uid,
                            "title" to course.title,
                            "code" to course.code,
                            "instructor" to course.instructor,
                            "category" to course.category,
                            "progressPercent" to course.progressPercent,
                            "completedModules" to course.completedModules,
                            "totalModules" to course.totalModules,
                            "nextLessonTitle" to course.nextLessonTitle,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val starterTasks = starterTasksForProgram(cleanProgram, starterCourses)
                starterTasks.forEach { task ->
                    val taskRef = studentDocRef.collection("studyTasks").document()
                    batch.set(
                        taskRef,
                        mapOf(
                            "userId" to uid,
                            "title" to task.title,
                            "courseCode" to task.courseCode,
                            "taskType" to task.taskType,
                            "dueLabel" to task.dueLabel,
                            "estimatedMinutes" to task.estimatedMinutes,
                            "completed" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStudentProfile(
        fullName: String,
        academicProgram: String,
        gradeLevel: String,
        dailyGoalMinutes: Long
    ): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim()
            val cleanProgram = academicProgram.trim()
            val cleanGrade = gradeLevel.trim()
            require(cleanName.length in 2..80) { "Full name must be between 2 and 80 characters." }
            require(cleanProgram.length in 2..60) { "Academic program must be 2 to 60 characters." }
            require(cleanGrade.length in 2..40) { "Grade level must be 2 to 40 characters." }
            val clampedGoal = dailyGoalMinutes.coerceIn(15L, 480L)

            val docRef = db.collection("students").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "fullName" to cleanName,
                    "academicProgram" to cleanProgram,
                    "gradeLevel" to cleanGrade,
                    "dailyGoalMinutes" to clampedGoal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logStudySession(minutes: Long, currentTotalMinutes: Long, currentStreakDays: Long): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val addMinutes = minutes.coerceIn(5L, 240L)
            val updatedTotal = (currentTotalMinutes + addMinutes).coerceAtMost(1_000_000L)
            val updatedStreak = currentStreakDays.coerceIn(1L, 3650L)

            val docRef = db.collection("students").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "totalStudyMinutes" to updatedTotal,
                    "streakDays" to updatedStreak,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCourse(
        title: String,
        code: String,
        instructor: String,
        category: CourseCategory,
        totalModules: Long,
        nextLessonTitle: String
    ): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/courses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanCode = code.trim().uppercase()
            val cleanInstructor = instructor.trim()
            val cleanLesson = nextLessonTitle.trim()

            require(cleanTitle.length in 2..80) { "Course title must be 2 to 80 characters." }
            require(cleanCode.length in 2..20) { "Course code must be 2 to 20 characters." }
            require(cleanInstructor.length in 2..60) { "Instructor name must be 2 to 60 characters." }
            require(cleanLesson.length in 1..100) { "Next lesson title is required." }
            val clampedModules = totalModules.coerceIn(1L, 100L)

            val docRef = db.collection("students").document(uid).collection("courses").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "code" to cleanCode,
                    "instructor" to cleanInstructor,
                    "category" to category.label,
                    "progressPercent" to 0L,
                    "completedModules" to 0L,
                    "totalModules" to clampedModules,
                    "nextLessonTitle" to cleanLesson,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun advanceCourseModule(course: Course): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/courses/${course.id}"
        return try {
            val uid = requireUserId()
            require(course.id.isNotBlank()) { "Course ID must not be blank." }
            val total = course.totalModules.coerceIn(1L, 100L)
            val nextCompleted = (course.completedModules + 1L).coerceAtMost(total)
            val nextPercent = ((nextCompleted.toDouble() / total.toDouble()) * 100.0)
                .roundToLong()
                .coerceIn(0L, 100L)
            val nextLesson = if (nextCompleted >= total) {
                "Course Completed — Review Capstone"
            } else {
                "Module ${nextCompleted + 1} Practice"
            }

            val docRef = db.collection("students").document(uid).collection("courses").document(course.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completedModules" to nextCompleted,
                    "progressPercent" to nextPercent,
                    "nextLessonTitle" to nextLesson,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCourse(courseId: String): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/courses/$courseId"
        return try {
            val uid = requireUserId()
            require(courseId.isNotBlank()) { "Course ID must not be blank." }
            val docRef = db.collection("students").document(uid).collection("courses").document(courseId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addStudyTask(
        title: String,
        courseCode: String,
        taskType: TaskType,
        dueLabel: String,
        estimatedMinutes: Long
    ): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/studyTasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanCode = courseCode.trim().uppercase()
            val cleanDue = dueLabel.trim()

            require(cleanTitle.length in 2..100) { "Task title must be 2 to 100 characters." }
            require(cleanCode.length in 2..20) { "Course code must be 2 to 20 characters." }
            require(cleanDue.length in 1..40) { "Due schedule label is required." }
            val clampedMinutes = estimatedMinutes.coerceIn(5L, 300L)

            val docRef = db.collection("students").document(uid).collection("studyTasks").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "courseCode" to cleanCode,
                    "taskType" to taskType.label,
                    "dueLabel" to cleanDue,
                    "estimatedMinutes" to clampedMinutes,
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleStudyTaskCompletion(taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/studyTasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val docRef = db.collection("students").document(uid).collection("studyTasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyTask(taskId: String): Result<Unit> {
        var docPath = "students/${auth.currentUser?.uid ?: "unauthenticated"}/studyTasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val docRef = db.collection("students").document(uid).collection("studyTasks").document(taskId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun starterCoursesForProgram(program: String): List<Course> {
        return when {
            program.contains("Computer", ignoreCase = true) ||
                program.contains("Data", ignoreCase = true) -> listOf(
                Course(
                    title = "Algorithms & Data Structures",
                    code = "CS 201",
                    instructor = "Dr. Elena Vance",
                    category = CourseCategory.STEM.label,
                    progressPercent = 30L,
                    completedModules = 3L,
                    totalModules = 10L,
                    nextLessonTitle = "Balanced Search Trees"
                ),
                Course(
                    title = "Linear Algebra & Matrices",
                    code = "MATH 210",
                    instructor = "Prof. Marcus Chen",
                    category = CourseCategory.STEM.label,
                    progressPercent = 25L,
                    completedModules = 2L,
                    totalModules = 8L,
                    nextLessonTitle = "Eigenvalues & Eigenvectors"
                ),
                Course(
                    title = "Academic Technical Writing",
                    code = "HUM 115",
                    instructor = "Dr. Clara Alvarez",
                    category = CourseCategory.Humanities.label,
                    progressPercent = 50L,
                    completedModules = 3L,
                    totalModules = 6L,
                    nextLessonTitle = "Structuring Research Abstracts"
                )
            )
            program.contains("Bio", ignoreCase = true) ||
                program.contains("Med", ignoreCase = true) -> listOf(
                Course(
                    title = "Cellular & Molecular Biology",
                    code = "BIO 204",
                    instructor = "Dr. Priya Nair",
                    category = CourseCategory.STEM.label,
                    progressPercent = 33L,
                    completedModules = 3L,
                    totalModules = 9L,
                    nextLessonTitle = "Signal Transduction Pathways"
                ),
                Course(
                    title = "Organic Chemistry Foundations",
                    code = "CHEM 212",
                    instructor = "Prof. Julian Brooks",
                    category = CourseCategory.STEM.label,
                    progressPercent = 20L,
                    completedModules = 2L,
                    totalModules = 10L,
                    nextLessonTitle = "Stereochemistry & Chirality"
                ),
                Course(
                    title = "Medical Ethics & Society",
                    code = "HUM 180",
                    instructor = "Dr. Hannah Sterling",
                    category = CourseCategory.Humanities.label,
                    progressPercent = 40L,
                    completedModules = 2L,
                    totalModules = 5L,
                    nextLessonTitle = "Clinical Case Evaluation"
                )
            )
            else -> listOf(
                Course(
                    title = "$program Core Seminar",
                    code = "EDU 201",
                    instructor = "Dr. Elena Vance",
                    category = CourseCategory.STEM.label,
                    progressPercent = 25L,
                    completedModules = 2L,
                    totalModules = 8L,
                    nextLessonTitle = "Foundational Frameworks"
                ),
                Course(
                    title = "Quantitative Reasoning",
                    code = "MATH 140",
                    instructor = "Prof. Marcus Chen",
                    category = CourseCategory.STEM.label,
                    progressPercent = 38L,
                    completedModules = 3L,
                    totalModules = 8L,
                    nextLessonTitle = "Probability & Inference"
                ),
                Course(
                    title = "Critical Writing & Rhetoric",
                    code = "ENG 105",
                    instructor = "Dr. Clara Alvarez",
                    category = CourseCategory.Humanities.label,
                    progressPercent = 50L,
                    completedModules = 3L,
                    totalModules = 6L,
                    nextLessonTitle = "Synthesizing Primary Sources"
                )
            )
        }
    }

    private fun starterTasksForProgram(program: String, courses: List<Course>): List<StudyTask> {
        val primaryCode = courses.getOrNull(0)?.code ?: "EDU 201"
        val secondaryCode = courses.getOrNull(1)?.code ?: "MATH 140"
        val thirdCode = courses.getOrNull(2)?.code ?: "ENG 105"
        return listOf(
            StudyTask(
                title = "Complete $program Module Checkpoint",
                courseCode = primaryCode,
                taskType = TaskType.Quiz.label,
                dueLabel = "Today, 7:00 PM",
                estimatedMinutes = 25L
            ),
            StudyTask(
                title = "Problem Set 3 Practice Sheet",
                courseCode = secondaryCode,
                taskType = TaskType.Assignment.label,
                dueLabel = "Tomorrow, 5:00 PM",
                estimatedMinutes = 45L
            ),
            StudyTask(
                title = "Annotate Weekly Seminar Reading",
                courseCode = thirdCode,
                taskType = TaskType.Reading.label,
                dueLabel = "Friday, 2:00 PM",
                estimatedMinutes = 30L
            )
        )
    }
}
