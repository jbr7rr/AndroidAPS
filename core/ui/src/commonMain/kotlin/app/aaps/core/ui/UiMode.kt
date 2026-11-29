package app.aaps.core.ui

enum class UiMode(val stringValue: String) {
    LIGHT("light"),
    DARK("dark"),
    TRUE_BLACK("true_black"),
    SYSTEM("system")
    ;

    companion object {

        fun fromString(name: String?) = entries.firstOrNull { it.stringValue == name } ?: SYSTEM
    }
}