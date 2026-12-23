package io.github.skynettheone.gauge.domain

/** How full a limit is, and so its colour: amber from 70%, red from 90%. */
enum class Level { Green, Amber, Red }

fun level(pct: Double): Level = when {
    pct >= 90 -> Level.Red
    pct >= 70 -> Level.Amber
    else -> Level.Green
}
