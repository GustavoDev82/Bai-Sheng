package com.grx.exclusive.logging

/**
 * Logger simples e leve para o Bai Sheng.
 * Em produção, substitua por Timber ou outro logger maduro.
 */
object Logger {

    private const val TAG_PREFIX = "BaiSheng"

    enum class Level { DEBUG, INFO, WARN, ERROR }

    @Volatile
    var minLevel: Level = if (android.os.Build.DEBUGGABLE) Level.DEBUG else Level.INFO

    /**
     * Registra uma mensagem de debug.
     */
    fun d(msg: String, tag: String? = null) {
        log(Level.DEBUG, msg, tag)
    }

    /**
     * Registra uma mensagem informativa.
     */
    fun i(msg: String, tag: String? = null) {
        log(Level.INFO, msg, tag)
    }

    /**
     * Registra um aviso.
     */
    fun w(msg: String, tag: String? = null) {
        log(Level.WARN, msg, tag)
    }

    /**
     * Registra um erro com stack trace opcional.
     */
    fun e(msg: String, throwable: Throwable? = null, tag: String? = null) {
        log(Level.ERROR, "$msg — ${throwable?.localizedMessage ?: "sem mensagem"}", tag)
        throwable?.printStackTrace()
    }

    private fun log(level: Level, msg: String, tag: String?) {
        if (level.ordinal < minLevel.ordinal) return

        val fullTag = "$TAG_PREFIX/${tag ?: defaultTag()}"
        when (level) {
            Level.DEBUG   -> android.util.Log.d(fullTag, msg)
            Level.INFO    -> android.util.Log.i(fullTag, msg)
            Level.WARN    -> android.util.Log.w(fullTag, msg)
            Level.ERROR   -> android.util.Log.e(fullTag, msg)
        }
    }

    /** Determina a tag automaticamente baseada na classe chamadora. */
    private fun defaultTag(): String {
        val stack = Thread.currentThread().stackTrace
        // [0]=log, [1]=d/i/w/e, [2]=caller
        return if (stack.size > 2) {
            val className = stack[2].className
            className.substringAfterLast('.')
                .takeIf { it.length <= 23 }
                ?: className.take(20)
        } else TAG_PREFIX
    }
}
