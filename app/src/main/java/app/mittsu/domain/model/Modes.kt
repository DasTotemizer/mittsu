package app.mittsu.domain.model

/** Real mode talks to WaniKani. Practice mode never does. */
enum class StudyMode { REAL, PRACTICE }

enum class ThemePreference { SYSTEM, LIGHT, DARK }

enum class Difficulty(val label: String) { EASY("Easy"), NORMAL("Normal"), HARD("Hard") }

enum class ReviewManagementMode(val label: String, val description: String) {
    STANDARD("Standard", "Show every review that is due, like WaniKani does."),
    DAILY_BALANCE("Daily Balance", "A steady daily target, oldest reviews first, with an estimate of when a backlog clears."),
    GENTLE_RECOVERY("Gentle Recovery", "For a big backlog: today's goal starts at half your target and grows by 5 each day you review. Apprentice items first, and lessons are best left until you've caught up."),
}
