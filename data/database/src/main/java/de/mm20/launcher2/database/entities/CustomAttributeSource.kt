package de.mm20.launcher2.database.entities

/**
 * Where a custom attribute was created.
 *
 * Manual edits always write [User]. AI tagging writes [Ai] so that its rows can be identified and
 * removed without touching anything the user made.
 */
enum class CustomAttributeSource(val value: String) {
    User("user"),
    Ai("ai"),
}
