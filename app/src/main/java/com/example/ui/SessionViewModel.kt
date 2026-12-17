package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Course
import com.example.data.CourseCategory
import com.example.data.StudentProfile
import com.example.data.StudentRepository
import com.example.data.StudyTask
import com.example.data.TaskType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StudentProfileUiState {
    data object Loading : StudentProfileUiState
    data object NeedsRegistration : StudentProfileUiState
    data class Registered(val profile: StudentProfile) : StudentProfileUiState
    data class Error(val message: String) : StudentProfileUiState
}

class StudentSessionViewModel(
    private val repository: StudentRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val profileState: StateFlow<StudentProfileUiState> = repository.observeStudentProfile(currentUserId)
        .map { profile ->
            if (profile == null) {
                StudentProfileUiState.NeedsRegistration
            } else {
                StudentProfileUiState.Registered(profile)
            }
        }
        .catch { error ->
            val rootError = unwrapFirestoreException(error)
            Log.w(TAG, "Error observing student profile", rootError)
            emit(StudentProfileUiState.Error(rootError.message ?: "Unable to load student profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StudentProfileUiState.Loading
        )

    val coursesState: StateFlow<UiState<List<Course>>> = repository.observeCourses(currentUserId)
        .map<List<Course>, UiState<List<Course>>> { UiState.Success(it) }
        .catch { error ->
            val rootError = unwrapFirestoreException(error)
            Log.w(TAG, "Error observing courses", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load courses"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val tasksState: StateFlow<UiState<List<StudyTask>>> = repository.observeStudyTasks(currentUserId)
        .map<List<StudyTask>, UiState<List<StudyTask>>> { UiState.Success(it) }
        .catch { error ->
            val rootError = unwrapFirestoreException(error)
            Log.w(TAG, "Error observing study tasks", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load study tasks"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun registerStudent(
        fullName: String,
        email: String,
        studentCode: String,
        academicProgram: String,
        gradeLevel: String,
        dailyGoalMinutes: Long,
        includeStarterCurriculum: Boolean
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _statusBanner.value = null
            val result = repository.registerStudentProfile(
                fullName = fullName,
                email = email,
                studentCode = studentCode,
                academicProgram = academicProgram,
                gradeLevel = gradeLevel,
                dailyGoalMinutes = dailyGoalMinutes,
                includeStarterCurriculum = includeStarterCurriculum
            )
            _isSubmitting.value = false
            result.onFailure { err ->
                _statusBanner.value = err.message ?: "Registration failed. Please check your entries."
            }
        }
    }

    fun updateProfile(
        fullName: String,
        academicProgram: String,
        gradeLevel: String,
        dailyGoalMinutes: Long
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.updateStudentProfile(
                fullName = fullName,
                academicProgram = academicProgram,
                gradeLevel = gradeLevel,
                dailyGoalMinutes = dailyGoalMinutes
            )
            _isSubmitting.value = false
            result.onSuccess {
                _statusBanner.value = "Student profile updated."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Could not update profile."
            }
        }
    }

    fun logStudyMinutes(minutes: Long, profile: StudentProfile) {
        viewModelScope.launch {
            val result = repository.logStudySession(
                minutes = minutes,
                currentTotalMinutes = profile.totalStudyMinutes,
                currentStreakDays = profile.streakDays
            )
            result.onSuccess {
                _statusBanner.value = "+${minutes}m study session logged!"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to log study session."
            }
        }
    }

    fun addCourse(
        title: String,
        code: String,
        instructor: String,
        category: CourseCategory,
        totalModules: Long,
        nextLessonTitle: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.addCourse(
                title = title,
                code = code,
                instructor = instructor,
                category = category,
                totalModules = totalModules,
                nextLessonTitle = nextLessonTitle
            )
            _isSubmitting.value = false
            result.onSuccess {
                _statusBanner.value = "Enrolled in $code."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to add course."
            }
        }
    }

    fun advanceCourseModule(course: Course) {
        viewModelScope.launch {
            val result = repository.advanceCourseModule(course)
            result.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to update course progress."
            }
        }
    }

    fun deleteCourse(courseId: String) {
        viewModelScope.launch {
            val result = repository.deleteCourse(courseId)
            result.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to remove course."
            }
        }
    }

    fun addStudyTask(
        title: String,
        courseCode: String,
        taskType: TaskType,
        dueLabel: String,
        estimatedMinutes: Long
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.addStudyTask(
                title = title,
                courseCode = courseCode,
                taskType = taskType,
                dueLabel = dueLabel,
                estimatedMinutes = estimatedMinutes
            )
            _isSubmitting.value = false
            result.onSuccess {
                _statusBanner.value = "Study task added to planner."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to add study task."
            }
        }
    }

    fun toggleTaskCompletion(task: StudyTask) {
        viewModelScope.launch {
            val result = repository.toggleStudyTaskCompletion(task.id, !task.completed)
            result.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to update study task."
            }
        }
    }

    fun deleteStudyTask(taskId: String) {
        viewModelScope.launch {
            val result = repository.deleteStudyTask(taskId)
            result.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to delete study task."
            }
        }
    }

    private fun unwrapFirestoreException(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val TAG = "StudentSessionVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
