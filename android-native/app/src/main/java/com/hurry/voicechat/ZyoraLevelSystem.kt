package com.hurry.voicechat

/**
 * Gift-only level progression. Each entry is the EXP required to move
 * from the current level to the next level; values for level ranges repeat.
 */
internal data class ZyoraLevelProgress(
    val level: Int,
    val expIntoLevel: Long,
    val expForNextLevel: Long,
    val expRemaining: Long
) {
    val fraction: Float
        get() = if (expForNextLevel <= 0L) 1f
        else (expIntoLevel.toDouble() / expForNextLevel.toDouble()).toFloat().coerceIn(0f, 1f)
}

private fun zyoraExpRequiredAtLevel(level: Int): Long = when (level.coerceIn(1, 100)) {
    1 -> 20_000L
    2 -> 50_000L
    3 -> 80_000L
    4 -> 120_000L
    5 -> 200_000L
    6 -> 260_000L
    7 -> 320_000L
    8 -> 400_000L
    9 -> 520_000L
    10 -> 650_000L
    in 11..20 -> 30_000_000L
    in 21..30 -> 80_000_000L
    in 31..40 -> 200_000_000L
    in 41..50 -> 800_000_000L
    in 51..60 -> 1_500_000_000L
    in 61..70 -> 3_000_000_000L
    in 71..80 -> 10_000_000_000L
    in 81..90 -> 500_000_000_000L
    else -> 1_500_000_000_000L
}

internal fun zyoraLevelProgress(totalExp: Long): ZyoraLevelProgress {
    var remaining = totalExp.coerceAtLeast(0L)
    var level = 1
    while (level < 100) {
        val required = zyoraExpRequiredAtLevel(level)
        if (remaining < required) {
            return ZyoraLevelProgress(level, remaining, required, required - remaining)
        }
        remaining -= required
        level++
    }
    return ZyoraLevelProgress(100, 0L, 0L, 0L)
}

internal fun zyoraFormatExp(value: Long): String = when {
    value >= 1_000_000_000_000L -> "${value / 1_000_000_000_000L}T"
    value >= 1_000_000_000L -> "${value / 1_000_000_000L}B"
    value >= 1_000_000L -> "${value / 1_000_000L}M"
    value >= 1_000L -> "${value / 1_000L}K"
    else -> value.toString()
}

internal fun zyoraLevelBadgeAsset(level: Int): String = when (level.coerceIn(1, 100)) {
    in 1..10 -> "IMG_20261028_004355.png"
    in 11..20 -> "IMG_20261028_004435.png"
    in 21..30 -> "IMG_20261028_004507.png"
    in 31..40 -> "IMG_20261028_004536.png"
    in 41..50 -> "IMG_20261028_004609.png"
    in 51..60 -> "IMG_20261028_004845.png"
    in 61..70 -> "IMG_20261028_004817.png"
    in 71..80 -> "IMG_20261028_004637.png"
    in 81..90 -> "IMG_20261028_004700.png"
    else -> "IMG_20261028_004732.png"
}
