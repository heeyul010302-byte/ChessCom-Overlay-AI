package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** UCI wrapper for the ARM64 Stockfish executable extracted into nativeLibraryDir. */
class StockfishEngine(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val lock = Any()
    private var process: Process? = null
    private var lines: LinkedBlockingQueue<String>? = null
    private var readerThread: Thread? = null
    // Android 10+ blocks execve() from the app's writable home directory.
    // Package the executable under jniLibs/arm64-v8a and run the extracted,
    // read-only file from ApplicationInfo.nativeLibraryDir instead.
    private val engineFile: File by lazy {
        File(appContext.applicationInfo.nativeLibraryDir, "libstockfish.so").also { target ->
            check(target.isFile && target.canExecute()) {
                "Stockfish ARM64 실행 파일이 APK에 없습니다. tools/build_stockfish_arm64.sh를 먼저 실행해 주세요."
            }
        }
    }

    data class Result(val bestMove: String, val ponder: String?, val score: String)

    fun analyze(fen: String): Result = synchronized(lock) {
        try {
            if (process == null || process?.isAlive != true) startEngine()
            send("isready"); waitFor("readyok", 5_000)
            send("position fen $fen")
            send("go movetime 500")
            val deadline = System.currentTimeMillis() + 5_500
            var best = ""
            var ponder: String? = null
            var score = "분석 완료"
            while (System.currentTimeMillis() < deadline) {
                val line = nextLine((deadline - System.currentTimeMillis()).coerceAtLeast(50))
                if (line.startsWith("info ") && line.contains(" score ")) {
                    val cp = Regex(" score cp (-?\\d+)").find(line)?.groupValues?.get(1)
                    val mate = Regex(" score mate (-?\\d+)").find(line)?.groupValues?.get(1)
                    if (cp != null) score = String.format("%+.2f", cp.toInt() / 100.0)
                    if (mate != null) score = "메이트 $mate"
                }
                if (line.startsWith("bestmove ")) {
                    val parts = line.split(Regex("\\s+"))
                    best = parts.getOrElse(1) { "" }
                    val pi = parts.indexOf("ponder")
                    if (pi >= 0 && pi + 1 < parts.size) ponder = parts[pi + 1]
                    break
                }
            }
            check(best.isNotBlank() && best != "(none)" && best != "0000") { "Stockfish가 추천 수를 반환하지 않았습니다." }
            Result(best, ponder, score)
        } catch (t: Throwable) {
            AppLogger.e("STOCKFISH", "Stockfish 분석 실패", t)
            stopEngine()
            throw t
        }
    }

    private fun startEngine() {
        stopEngine()
        AppLogger.i("STOCKFISH", "엔진 실행 파일 확인 · exists=${engineFile.isFile} · executable=${engineFile.canExecute()}")
        val p = ProcessBuilder(engineFile.absolutePath)
            .directory(engineFile.parentFile)
            .redirectErrorStream(true)
            .start()
        val q = LinkedBlockingQueue<String>()
        process = p; lines = q
        readerThread = Thread({
            try {
                BufferedReader(InputStreamReader(p.inputStream)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        q.offer(line)
                    }
                }
            } catch (_: Exception) { }
            finally { q.offer("__STOCKFISH_EOF__") }
        }, "Stockfish-UCI-Reader").apply { isDaemon = true; start() }
        send("uci"); waitFor("uciok", 12_000)
        send("setoption name Threads value 2")
        send("setoption name Hash value 64")
        send("isready"); waitFor("readyok", 12_000)
        AppLogger.i("STOCKFISH", "UCI 엔진 초기화 완료")
    }

    private fun send(command: String) {
        val p = process ?: error("Stockfish가 시작되지 않았습니다.")
        check(p.isAlive) { "Stockfish 프로세스가 종료되었습니다." }
        p.outputStream.write((command + "\n").toByteArray(Charsets.UTF_8))
        p.outputStream.flush()
    }

    private fun nextLine(timeoutMs: Long): String {
        val q = lines ?: error("Stockfish 출력 대기열이 없습니다.")
        val line = q.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: throw IllegalStateException("Stockfish 응답 시간 초과")
        if (line == "__STOCKFISH_EOF__") throw IllegalStateException("Stockfish 출력이 종료되었습니다.")
        return line
    }

    private fun waitFor(token: String, timeoutMs: Long) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (nextLine((deadline - System.currentTimeMillis()).coerceAtLeast(50)).contains(token)) return
        }
        error("Stockfish 초기화 응답 시간 초과: $token")
    }

    private fun stopEngine() {
        val p = process
        process = null; lines = null; readerThread = null
        if (p != null) {
            try { if (p.isAlive) { p.outputStream.write("quit\n".toByteArray()); p.outputStream.flush(); if (!p.waitFor(700, TimeUnit.MILLISECONDS)) p.destroyForcibly() } } catch (_: Exception) { p.destroyForcibly() }
        }
    }

    override fun close() = synchronized(lock) { stopEngine() }
}
