package dev.nexus.core.bootstrap

/**
 * Converts Mojang's structured argument metadata into an ordered argument
 * vector. It does not join arguments into a shell command.
 */
class LaunchArgumentResolver {
    fun resolveGameArguments(
        metadata: GameVersionMetadata,
        environment: LibraryEnvironment,
        placeholders: Map<String, String>
    ): List<String> {
        if (metadata.gameArguments.isEmpty() && !metadata.legacyGameArguments.isNullOrBlank()) {
            return tokenizeLegacy(metadata.legacyGameArguments!!)
                .map { expand(it, placeholders) }
        }
        return resolveEntries(metadata.gameArguments, environment, placeholders)
    }

    fun resolveJvmArguments(
        metadata: GameVersionMetadata,
        environment: LibraryEnvironment,
        placeholders: Map<String, String>
    ): List<String> = resolveEntries(metadata.jvmArguments, environment, placeholders)

    private fun resolveEntries(
        entries: List<VersionArgument>,
        environment: LibraryEnvironment,
        placeholders: Map<String, String>
    ): List<String> = buildList {
        entries.forEach { entry ->
            if (isAllowed(entry.rules, environment)) {
                entry.values.forEach { add(expand(it, placeholders)) }
            }
        }
    }

    private fun expand(value: String, placeholders: Map<String, String>): String {
        val pattern = Regex("""\$\{([^}]+)}""")
        return pattern.replace(value) { match ->
            val key = match.groupValues[1]
            placeholders[key] ?: error("Missing launch placeholder: $key")
        }
    }

    private fun isAllowed(rules: List<LibraryRule>, environment: LibraryEnvironment): Boolean {
        if (rules.isEmpty()) return true
        var allowed = false
        rules.forEach { rule ->
            if (!matches(rule, environment)) return@forEach
            when (rule.action) {
                "allow" -> allowed = true
                "disallow" -> allowed = false
            }
        }
        return allowed
    }

    private fun matches(rule: LibraryRule, environment: LibraryEnvironment): Boolean {
        if (rule.osName != null && rule.osName != environment.osName) return false
        if (rule.osArch != null && !regexMatches(rule.osArch, environment.osArch)) return false
        if (rule.osVersion != null && !regexMatches(rule.osVersion, environment.osVersion)) return false
        return rule.features.all { (name, expected) -> environment.features[name] == expected }
    }

    private fun regexMatches(pattern: String, value: String): Boolean =
        runCatching { Regex(pattern).containsMatchIn(value) }.getOrDefault(false)

    private fun tokenizeLegacy(commandLine: String): List<String> {
        val result = mutableListOf<String>()
        val token = StringBuilder()
        var quote: Char? = null
        var escaped = false
        commandLine.forEach { character ->
            when {
                escaped -> {
                    token.append(character)
                    escaped = false
                }
                character == '\\' -> escaped = true
                quote != null && character == quote -> quote = null
                quote != null -> token.append(character)
                character == '"' || character == '\'' -> quote = character
                character.isWhitespace() -> {
                    if (token.isNotEmpty()) {
                        result += token.toString()
                        token.setLength(0)
                    }
                }
                else -> token.append(character)
            }
        }
        require(quote == null) { "Unterminated quote in legacy Minecraft arguments" }
        if (escaped) token.append('\\')
        if (token.isNotEmpty()) result += token.toString()
        return result
    }
}
