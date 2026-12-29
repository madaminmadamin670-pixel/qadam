package uz.qadam.app.lang

/** Languages of the interface. [label] is always written in the language itself. */
enum class Lang(val tag: String, val label: String) {
    UZBEK("uz", "Oʻzbekcha"),
    UZBEK_CYRILLIC("uz-Cyrl", "Ўзбекча"),
    RUSSIAN("ru", "Русский"),
    ENGLISH("en", "English"),
    ;

    companion object {
        fun of(language: String, script: String?): Lang = when (language) {
            "uz" -> if (script == "Cyrl") UZBEK_CYRILLIC else UZBEK
            "ru" -> RUSSIAN
            else -> ENGLISH
        }

        /** For a tag such as "uz-Cyrl-UZ". */
        fun of(tag: String): Lang = tag.split('-', '_').let { of(it.first(), it.getOrNull(1)) }
    }
}
