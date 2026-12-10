package com.dscorp.ispadmin.observability

object ObsSanitize {
    const val REDACTED = "[redacted]"
    private val SENSITIVE_KEY = Regex(
        "(?i)(password|passwd|passphrase|contrase|token|authorization|api[_-]?key|secret|dni|phone|ruc|creditcard|email)"
    )

    /** True when a key, field tag or label names data that must never leave the device. */
    fun isSensitiveName(name: String?): Boolean = name != null && SENSITIVE_KEY.containsMatchIn(name)

    fun sanitizeMap(input: Map<String, Any?>?, sanitize: Boolean): Map<String, Any?>? {
        if (input == null) return null
        if (!sanitize) return input
        return input.mapValues { (key, value) -> sanitizeEntry(key, value) }
    }

    private fun sanitizeEntry(key: String?, value: Any?): Any? = when {
        key != null && SENSITIVE_KEY.containsMatchIn(key) -> REDACTED
        else -> sanitizeValue(value)
    }

    private fun sanitizeValue(value: Any?): Any? = when (value) {
        is Map<*, *> -> value.entries.associate { (k, v) -> k to sanitizeEntry(k?.toString(), v) }
        is List<*> -> value.map(::sanitizeValue)
        else -> value
    }
}
