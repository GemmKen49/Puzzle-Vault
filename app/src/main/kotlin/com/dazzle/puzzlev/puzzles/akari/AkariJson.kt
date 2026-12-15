package com.dazzle.puzzlev.puzzles.akari

import kotlinx.serialization.json.Json

private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun encodeAkariInfo(i: AkariPuzzleInfo): String = codec.encodeToString(AkariPuzzleInfo.serializer(), i)
internal fun decodeAkariInfo(s: String): AkariPuzzleInfo = codec.decodeFromString(AkariPuzzleInfo.serializer(), s)
internal fun encodeAkariSnapshot(s: AkariSnapshot): String = codec.encodeToString(AkariSnapshot.serializer(), s)
internal fun decodeAkariSnapshot(s: String): AkariSnapshot = codec.decodeFromString(AkariSnapshot.serializer(), s)

fun AkariForm.toJson(): String = codec.encodeToString(AkariForm.serializer(), this)

/** Parses a stored form; unreadable JSON gives null so callers can fall back to defaults. */
fun parseAkariForm(json: String): AkariForm? =
    try { codec.decodeFromString(AkariForm.serializer(), json).normalized() } catch (e: Exception) { null }
