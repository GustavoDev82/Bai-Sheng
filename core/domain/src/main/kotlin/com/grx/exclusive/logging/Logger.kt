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
            Level.DEBUG   -> logD(fullTag, msg)
            Level.INFO    -> logI(fullTag, msg)
            Level.WARN    -> logW(fullTag, msg)
            Level.ERROR   -> logE(fullTag, msg)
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

private fun logV(tag: String, msg: String, tr: Throwable? = null) = emitLog("V", tag, msg, tr)
private fun logD(tag: String, msg: String, tr: Throwable? = null) = emitLog("D", tag, msg, tr)
private fun logI(tag: String, msg: String, tr: Throwable? = null) = emitLog("I", tag, msg, tr)
private fun logW(tag: String, msg: String, tr: Throwable? = null) = emitLog("W", tag, msg, tr)
private fun logE(tag: String, msg: String, tr: Throwable? = null) = emitLog("E", tag, msg, tr)
private fun logWTF(tag: String, msg: String, tr: Throwable? = null) = emitLog("WTF", tag, msg, tr)

private fun emitLog(level: String, tag: String, msg: String, tr: Throwable? = null) {
    val line = "[$level/$tag] $msg"
    if (level == "E" || level == "W" || level == "WTF") {
        System.err.println(line)
        tr?.printStackTrace(System.err)
    } else {
        println(line)
        tr?.printStackTrace(System.out)
    }
}
