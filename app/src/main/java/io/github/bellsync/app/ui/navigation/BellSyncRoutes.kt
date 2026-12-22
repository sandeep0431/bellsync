package io.github.bellsync.app.ui.navigation

object BellSyncRoutes {
    const val HOME = "home"
    const val TIMETABLE = "timetable"
    const val ATTENDANCE = "attendance"
    const val SETTINGS = "settings"

    const val ONBOARDING = "onboarding"
    const val OCR_IMPORT = "ocr_import"
    const val OCR_REVIEW = "ocr_review"
    const val CLASS_EDITOR = "class_editor"
    const val SUBJECT_DETAIL = "subject_detail"
    const val ATTENDANCE_HISTORY = "attendance_history"
    const val ABOUT = "about"

    fun classEditor(classId: Long? = null, dayOfWeek: Int? = null): String {
        val params = buildList {
            if (classId != null) add("classId=$classId")
            if (dayOfWeek != null) add("day=$dayOfWeek")
        }
        return if (params.isEmpty()) CLASS_EDITOR else "$CLASS_EDITOR?${params.joinToString("&")}"
    }

    fun subjectDetail(subjectId: Long): String = "$SUBJECT_DETAIL/$subjectId"
}
