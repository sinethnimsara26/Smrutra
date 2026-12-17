package com.smrutra.app

import kotlin.random.Random

internal data class IdleBeat(val cell: Int, val holdMs: Long)

internal var lastInteraction = 0L
internal class RestGate(random: Random) {
    val waitMs = random.nextLong(90000,150001)
    private var consumed = false
    val done get() = consumed
    fun start(elapsed: Long): Boolean {
        if (consumed || elapsed < waitMs) return false
        consumed = true
        return true
    }
}
internal fun idleCycle(random: Random, previous: Int = -1): List<IdleBeat> = buildList {
    fun pose(cell: Int, min: Int, max: Int) {
        add(IdleBeat(cell, random.nextInt(min, max).toLong()))
    }
    val phrases = listOf(
        listOf(1, 2, 3, 2, 4, 5),
        listOf(6, 7, 8, 9, 10, 11),
        listOf(12, 13, 14),
        listOf(15, 16, 17),
        listOf(17, 12, 16),
        listOf(5, 4, 15, 14),
        listOf(11, 9, 8, 7, 6)
    ).shuffled(random).toMutableList()
    if (phrases.first().first() == previous) phrases.add(phrases.removeAt(0))
    pose(0, 900, 1700)
    for (phrase in phrases) {
        for (cell in phrase) {
            when (cell) {
                1, 5, 6, 11 -> pose(cell, 125, 240)
                2, 3, 7, 9 -> pose(cell, 220, 360)
                8, 10, 13 -> pose(cell, 460, 850)
                else -> pose(cell, 630, 1250)
            }
        }
        pose(0, 1150, 2800)
    }
}
internal fun chairCycle(random: Random): List<IdleBeat> = buildList {
    fun pose(cell: Int, min: Int, max: Int) {
        add(IdleBeat(cell, random.nextInt(min, max).toLong()))
    }
    pose(18, 600, 900)
    for (cell in 19..22) pose(cell, 280, 440)
    pose(23, 600, 1100)
    pose(24, 1800, 3400)
    pose(25, 1700, 3100)
    if (random.nextBoolean()) {
        pose(24, 580, 1200)
        pose(29, 800, 1400)
        pose(25, 740, 1250)
    }
    pose(26, 1600, 3200)
    pose(27, 3000, 6100)
    if (random.nextBoolean()) {
        pose(26, 500, 970)
        pose(27, 1050, 2300)
    }
    pose(28, 1050, 1650)
    pose(29, 1250, 2100)
    pose(24, 1000, 2400)
    for (cell in 23 downTo 18) pose(cell, 210, 395)
}

// Keep this walk in sync with tools/Bake-IdleMotion.ps1. Each edge is stored once.
internal val idleEdges = listOf(0,1,2,3,2,4,5,0,6,7,8,9,10,11,0,12,13,14,0,15,16,17,0,17,12,
    16,0,5,4,15,14,0,11,9,8,7,6,0,18,19,20,21,22,23,24,25,26,27,28,29,24,25,29)
    .zipWithNext().distinctBy { (a,b) -> minOf(a,b) to maxOf(a,b) }.toSet()

internal val scoutEdges = setOf(0 to 30, 30 to 31, 31 to 32)
internal fun idleEdge(from: Int, target: Int): Pair<Int, Int> =
    if ((from to target) in idleEdges || (from to target) in scoutEdges) from to target else target to from
