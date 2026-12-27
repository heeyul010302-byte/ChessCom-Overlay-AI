package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small app-owned diagnostic log. It does not request access to Android's global logcat. */
object AppLogger {
    private const val TAG = "ChessOverlay"
    private const val MAX_LOG_BYTES = 512 * 1024L
    private const val LOG_FILE_NAME = "chess-overlay.log"
    private val lock = Any()
    @Volatile private var appContext: Context? = null
    @Volatile private var handlerInstalled = false
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!handlerInstalled) {
            synchronized(lock) {
                if (!handlerInstalled) {
                    previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                        e("FATAL", "처리되지 않은 예외 · thread=${thread.name}", error)
                        previousHandler?.uncaughtException(thread, error)
                    }
                    handlerInstalled = true
                    i("APP", "로그 시스템 시작 · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
                }
            }
        }
    }

    fun d(tag: String, message: String) = write(Log.DEBUG, "DEBUG", tag, message, null)
    fun i(tag: String, message: String) = write(Log.INFO, "INFO", tag, message, null)
    fun w(tag: String, message: String, error: Throwable? = null) = write(Log.WARN, "WARN", tag, message, error)
    fun e(tag: String, message: String, error: Throwable? = null) = write(Log.ERROR, "ERROR", tag, message, error)

    private fun write(priority: Int, level: String, tag: String, message: String, error: Throwable?) {
        when (priority) {
            Log.DEBUG -> Log.d(TAG, "[$tag] $message", error)
            Log.INFO -> Log.i(TAG, "[$tag] $message", error)
            Log.WARN -> Log.w(TAG, "[$tag] $message", error)
            else -> Log.e(TAG, "[$tag] $message", error)
        }
        val context = appContext ?: return
        val stamp = timeFormat.get().format(Date())
        val stack = error?.let { "\n${Log.getStackTraceString(it)}" }.orEmpty()
        val line = "$stamp [$level] [$tag] $message$stack\n"
        synchronized(lock) {
            runCatching {
                val file = logFile(context)
                file.parentFile?.mkdirs()
                val bytes = line.toByteArray(Charsets.UTF_8)
                if (file.exists() && file.length() + bytes.size > MAX_LOG_BYTES) {
                    val existing = file.readBytes()
                    val keepFrom = (existing.size - (MAX_LOG_BYTES / 2).toInt()).coerceAtLeast(0)
                    val kept = existing.copyOfRange(keepFrom, existing.size)
                    file.writeBytes(kept)
                }
                file.appendBytes(bytes)
            }.onFailure { Log.e(TAG, "앱 로그 파일 기록 실패", it) }
        }
    }

    fun read(context: Context): String {
        init(context)
        return synchronized(lock) {
            runCatching { logFile(context.applicationContext).takeIf { it.exists() }?.readText(Charsets.UTF_8).orEmpty() }
                .getOrElse { "로그 파일을 읽지 못했습니다: ${it.message}" }
        }
    }

    fun clear(context: Context) {
        init(context)
        synchronized(lock) {
            runCatching {
                val file = logFile(context.applicationContext)
                file.parentFile?.mkdirs()
                file.writeText("", Charsets.UTF_8)
            }.onFailure { Log.e(TAG, "로그 파일 삭제 실패", it) }
        }
        i("LOG_VIEWER", "사용자가 로그를 초기화했습니다.")
    }

    private fun logFile(context: Context) = File(context.filesDir, LOG_FILE_NAME)
}
