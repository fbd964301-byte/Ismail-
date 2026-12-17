package com.example.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AcademicCatalog
import com.example.data.CourseCategory
import com.example.data.StudentProfile
import com.example.data.TaskType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCourseDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        code: String,
        instructor: String,
        category: CourseCategory,
        totalModules: Long,
        nextLessonTitle: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var instructor by remember { mutableStateOf("") }
    var nextLesson by remember { mutableStateOf("Introduction & Syllabus") }
    var category by remember { mutableStateOf(CourseCategory.STEM) }
    var totalModules by remember { mutableLongStateOf(8L) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val moduleCounts = listOf(4L, 6L, 8L, 10L, 12L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enroll in Course", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Course Title") },
                    placeholder = { Text("e.g., Machine Learning Basics") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_course_title_input")
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; validationError = null },
                    label = { Text("Course Code") },
                    placeholder = { Text("e.g., CS 310") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_course_code_input")
                )
                OutlinedTextField(
                    value = instructor,
                    onValueChange = { instructor = it; validationError = null },
                    label = { Text("Instructor") },
                    placeholder = { Text("e.g., Dr. Linnea Patel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_course_instructor_input")
                )
                OutlinedTextField(
                    value = nextLesson,
                    onValueChange = { nextLesson = it; validationError = null },
                    label = { Text("First / Next Lesson") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Subject Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CourseCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.label) }
                        )
                    }
                }
                Text("Total Modules", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    moduleCounts.forEach { count ->
                        FilterChip(
                            selected = totalModules == count,
                            onClick = { totalModules = count },
                            label = { Text("$count") }
                        )
                    }
                }
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = title.trim()
                    val c = code.trim()
                    val i = instructor.trim()
                    val l = nextLesson.trim()
                    when {
                        t.length !in 2..80 -> validationError = "Course title must be 2 to 80 characters."
                        c.length !in 2..20 -> validationError = "Course code must be 2 to 20 characters."
                        i.length !in 2..60 -> validationError = "Instructor must be 2 to 60 characters."
                        l.isEmpty() || l.length > 100 -> validationError = "Lesson title must be 1 to 100 characters."
                        else -> onConfirm(t, c, i, category, totalModules, l)
                    }
                },
                modifier = Modifier.testTag("dialog_confirm_add_course")
            ) {
                Text("Enroll")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddStudyTaskDialog(
    defaultCourseCode: String,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        courseCode: String,
        taskType: TaskType,
        dueLabel: String,
        estimatedMinutes: Long
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var courseCode by remember { mutableStateOf(defaultCourseCode.ifBlank { "CS 201" }) }
    var dueLabel by remember { mutableStateOf("Tomorrow, 6:00 PM") }
    var taskType by remember { mutableStateOf(TaskType.Assignment) }
    var estimatedMinutes by remember { mutableLongStateOf(30L) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val durations = listOf(15L, 30L, 45L, 60L, 90L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Study Task", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Task Title") },
                    placeholder = { Text("e.g., Review Chapter 4 Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_task_title_input")
                )
                OutlinedTextField(
                    value = courseCode,
                    onValueChange = { courseCode = it; validationError = null },
                    label = { Text("Course Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_task_course_input")
                )
                OutlinedTextField(
                    value = dueLabel,
                    onValueChange = { dueLabel = it; validationError = null },
                    label = { Text("Due Schedule") },
                    placeholder = { Text("e.g., Friday, 4:00 PM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Task Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskType.entries.forEach { item ->
                        FilterChip(
                            selected = taskType == item,
                            onClick = { taskType = item },
                            label = { Text(item.label) }
                        )
                    }
                }
                Text("Estimated Time", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    durations.forEach { mins ->
                        FilterChip(
                            selected = estimatedMinutes == mins,
                            onClick = { estimatedMinutes = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = title.trim()
                    val c = courseCode.trim()
                    val d = dueLabel.trim()
                    when {
                        t.length !in 2..100 -> validationError = "Task title must be 2 to 100 characters."
                        c.length !in 2..20 -> validationError = "Course code must be 2 to 20 characters."
                        d.isEmpty() || d.length > 40 -> validationError = "Due label must be 1 to 40 characters."
                        else -> onConfirm(t, c, taskType, d, estimatedMinutes)
                    }
                },
                modifier = Modifier.testTag("dialog_confirm_add_task")
            ) {
                Text("Add Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileDialog(
    profile: StudentProfile,
    onDismiss: () -> Unit,
    onConfirm: (
        fullName: String,
        academicProgram: String,
        gradeLevel: String,
        dailyGoalMinutes: Long
    ) -> Unit
) {
    var fullName by remember(profile) { mutableStateOf(profile.fullName) }
    var selectedProgram by remember(profile) { mutableStateOf(profile.academicProgram) }
    var selectedGrade by remember(profile) { mutableStateOf(profile.gradeLevel) }
    var dailyGoal by remember(profile) { mutableLongStateOf(profile.dailyGoalMinutes) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val goalOptions = listOf(30L, 45L, 60L, 90L, 120L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Student Profile", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; validationError = null },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input")
                )
                Text("Academic Program", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AcademicCatalog.programs.forEach { prog ->
                        FilterChip(
                            selected = selectedProgram == prog,
                            onClick = { selectedProgram = prog },
                            label = { Text(prog) }
                        )
                    }
                }
                Text("Grade Level", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AcademicCatalog.gradeLevels.forEach { grade ->
                        FilterChip(
                            selected = selectedGrade == grade,
                            onClick = { selectedGrade = grade },
                            label = { Text(grade) }
                        )
                    }
                }
                Text("Daily Study Goal", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    goalOptions.forEach { mins ->
                        FilterChip(
                            selected = dailyGoal == mins,
                            onClick = { dailyGoal = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = fullName.trim()
                    if (trimmed.length !in 2..80) {
                        validationError = "Full name must be 2 to 80 characters."
                    } else {
                        onConfirm(trimmed, selectedProgram, selectedGrade, dailyGoal)
                    }
                },
                modifier = Modifier.testTag("dialog_confirm_edit_profile")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
