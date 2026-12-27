package com.heeyul010302byte.chesscomoverlay

/** Screen-order 64-square classification -> chess FEN. The original app assumes the bottom side moves. */
object ChessFen {
    private val symbols = mapOf(
        "wP" to 'P', "wN" to 'N', "wB" to 'B', "wR" to 'R', "wQ" to 'Q', "wK" to 'K',
        "bP" to 'p', "bN" to 'n', "bB" to 'b', "bR" to 'r', "bQ" to 'q', "bK" to 'k'
    )

    data class Position(val fen: String, val turn: Char, val whiteAtBottom: Boolean)

    /**
     * Infers which color is physically at the bottom of the screenshot. The two kings
     * receive extra weight; a tie uses the previous/configured orientation as fallback.
     */
    fun inferWhiteAtBottom(pieces: List<String>, fallback: Boolean = true): Boolean {
        require(pieces.size == 64) { "기물 인식 결과 64칸이 필요합니다." }
        var bottomScore = 0
        pieces.forEachIndexed { index, label ->
            if (label == "empty") return@forEachIndexed
            val sign = when {
                label.startsWith("w") -> 1
                label.startsWith("b") -> -1
                else -> return@forEachIndexed
            }
            val onBottom = index / 8 >= 4
            val weight = if (label == "wK" || label == "bK") 5 else 1
            bottomScore += sign * (if (onBottom) 1 else -1) * weight
        }
        return when {
            bottomScore > 0 -> true
            bottomScore < 0 -> false
            else -> fallback
        }
    }

    fun fromScreenPieces(pieces: List<String>, whiteAtBottom: Boolean, turnMode: String = "auto"): Position {
        require(pieces.size == 64) { "기물 인식 결과 64칸이 필요합니다." }
        val board = Array(8) { CharArray(8) { ' ' } } // [rank from 8 to 1][file a to h]
        for (screenIndex in 0 until 64) {
            val label = pieces[screenIndex]
            if (label == "empty") continue
            val symbol = symbols[label] ?: error("알 수 없는 기물 종류: $label")
            val row = screenIndex / 8
            val col = screenIndex % 8
            val rankIndex = if (whiteAtBottom) row else 7 - row
            val fileIndex = if (whiteAtBottom) col else 7 - col
            board[rankIndex][fileIndex] = symbol
        }

        val all = board.flatMap { it.toList() }.filter { it != ' ' }
        require(all.count { it == 'K' } == 1 && all.count { it == 'k' } == 1) {
            "킹이 정확히 하나씩 인식되지 않았습니다. 기물 인식 상태를 확인하세요."
        }
        require(all.count { it == 'P' } <= 8 && all.count { it == 'p' } <= 8) {
            "폰 개수가 정상 범위를 벗어났습니다. 인식 결과를 다시 확인하세요."
        }
        require(all.count { it.isUpperCase() } <= 16 && all.count { it.isLowerCase() } <= 16) {
            "한쪽 기물 수가 정상 범위를 벗어났습니다."
        }
        val ranks = board.map { rank ->
            val out = StringBuilder(); var empty = 0
            for (piece in rank) {
                if (piece == ' ') empty++ else {
                    if (empty > 0) { out.append(empty); empty = 0 }
                    out.append(piece)
                }
            }
            if (empty > 0) out.append(empty)
            out.toString()
        }
        // "Auto" means the player at the physical bottom of the screenshot moves.
        // This uses the separately resolved board orientation, not the AI/Human layout preset.
        val autoTurn = if (whiteAtBottom) 'w' else 'b'
        val turn = when (turnMode) {
            "w" -> 'w'
            "b" -> 'b'
            else -> autoTurn
        }

        // Basic legality checks corresponding to the most useful python-chess
        // Board.is_valid() protections for a screenshot-derived position.
        require(board[0].none { it == 'P' || it == 'p' } && board[7].none { it == 'P' || it == 'p' }) {
            "첫째 또는 여덟째 줄에 폰이 있어 인식 포지션이 올바르지 않습니다."
        }
        val whiteKing = locateKing(board, 'K')
        val blackKing = locateKing(board, 'k')
        require(kingsNotAdjacent(whiteKing, blackKing)) {
            "두 킹이 서로 인접해 있습니다. 모서리와 기물 인식을 확인하세요."
        }
        val opponentKing = if (turn == 'w') blackKing else whiteKing
        val movingSideIsWhite = turn == 'w'
        require(!isSquareAttacked(board, opponentKing.first, opponentKing.second, movingSideIsWhite)) {
            "차례가 아닌 쪽의 킹이 공격받고 있습니다. 추천 기준 또는 기물 인식을 확인하세요."
        }

        return Position(ranks.joinToString("/") + " $turn - - 0 1", turn, whiteAtBottom)
    }

    private fun locateKing(board: Array<CharArray>, king: Char): Pair<Int, Int> {
        for (row in 0..7) for (col in 0..7) if (board[row][col] == king) return row to col
        error("킹을 찾지 못했습니다.")
    }

    private fun kingsNotAdjacent(a: Pair<Int, Int>, b: Pair<Int, Int>): Boolean =
        maxOf(kotlin.math.abs(a.first - b.first), kotlin.math.abs(a.second - b.second)) > 1

    /** Returns whether a square is attacked by the indicated side. Board row 0 is rank 8. */
    private fun isSquareAttacked(board: Array<CharArray>, row: Int, col: Int, byWhite: Boolean): Boolean {
        val pawn = if (byWhite) 'P' else 'p'
        val pawnSourceRow = if (byWhite) row + 1 else row - 1
        for (dc in intArrayOf(-1, 1)) {
            val c = col + dc
            if (pawnSourceRow in 0..7 && c in 0..7 && board[pawnSourceRow][c] == pawn) return true
        }

        val knight = if (byWhite) 'N' else 'n'
        val knightOffsets = arrayOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2,
            1 to -2, 1 to 2, 2 to -1, 2 to 1
        )
        for ((dr, dc) in knightOffsets) {
            val r = row + dr; val c = col + dc
            if (r in 0..7 && c in 0..7 && board[r][c] == knight) return true
        }

        val king = if (byWhite) 'K' else 'k'
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val r = row + dr; val c = col + dc
            if (r in 0..7 && c in 0..7 && board[r][c] == king) return true
        }

        val directions = arrayOf(
            Triple(-1, 0, false), Triple(1, 0, false), Triple(0, -1, false), Triple(0, 1, false),
            Triple(-1, -1, true), Triple(-1, 1, true), Triple(1, -1, true), Triple(1, 1, true)
        )
        for ((dr, dc, diagonal) in directions) {
            var r = row + dr; var c = col + dc
            while (r in 0..7 && c in 0..7) {
                val piece = board[r][c]
                if (piece != ' ') {
                    val belongsToAttacker = if (byWhite) piece.isUpperCase() else piece.isLowerCase()
                    if (belongsToAttacker) {
                        val kind = piece.lowercaseChar()
                        if (kind == 'q' || (diagonal && kind == 'b') || (!diagonal && kind == 'r')) return true
                    }
                    break
                }
                r += dr; c += dc
            }
        }
        return false
    }
}
