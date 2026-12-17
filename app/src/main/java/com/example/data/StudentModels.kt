package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val studentCode: String = "",
    val academicProgram: String = "",
    val gradeLevel: String = "",
    val dailyGoalMinutes: Long = 60L,
    val streakDays: Long = 1L,
    val totalStudyMinutes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Course(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val code: String = "",
    val instructor: String = "",
    val category: String = CourseCategory.STEM.label,
    val progressPercent: Long = 0L,
    val completedModules: Long = 0L,
    val totalModules: Long = 8L,
    val nextLessonTitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val courseCode: String = "",
    val taskType: String = TaskType.Assignment.label,
    val dueLabel: String = "",
    val estimatedMinutes: Long = 30L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CourseCategory(val label: String) {
    STEM("STEM"),
    Humanities("Humanities"),
    Languages("Languages"),
    Arts("Arts"),
    Business("Business");

    companion object {
        fun fromRaw(raw: String): CourseCategory =
            entries.firstOrNull { it.label == raw } ?: STEM
    }
}

enum class TaskType(val label: String) {
    Assignment("Assignment"),
    Quiz("Quiz"),
    Reading("Reading"),
    Lab("Lab");

    companion object {
        fun fromRaw(raw: String): TaskType =
            entries.firstOrNull { it.label == raw } ?: Assignment
    }
}

object AcademicCatalog {
    val programs = listOf(
        "Computer Science",
        "Data Science",
        "Pre-Med Biology",
        "Applied Mathematics",
        "Digital Design",
        "Business Analytics",
        "General Honors"
    )

    val gradeLevels = listOf(
        "High School",
        "Freshman",
        "Sophomore",
        "Junior",
        "Senior",
        "Graduate"
    )
}
