package com.scalpel.app.core

data class ExecResult(
    val code: Int,
    val out: String,
    val err: String = "",
) {
    val ok: Boolean get() = code == 0

    val text: String
        get() = listOf(out, err)
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
            .ifEmpty { if (ok) "(无输出)" else "exit=$code" }

    fun firstLine(): String = text.lineSequence().firstOrNull()?.trim().orEmpty()
}
