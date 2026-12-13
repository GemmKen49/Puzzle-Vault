package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.json.Json

private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun encodeInfo(info: SudokuPuzzleInfo): String = codec.encodeToString(SudokuPuzzleInfo.serializer(), info)
internal fun decodeInfo(json: String): SudokuPuzzleInfo = codec.decodeFromString(SudokuPuzzleInfo.serializer(), json)

fun GeneratorForm.toJson(): String = codec.encodeToString(GeneratorForm.serializer(), this)

/** Parses a stored form; unreadable JSON gives null so callers can fall back to defaults. */
fun parseGeneratorForm(json: String): GeneratorForm? =
    try { codec.decodeFromString(GeneratorForm.serializer(), json).normalized() } catch (e: Exception) { null }
