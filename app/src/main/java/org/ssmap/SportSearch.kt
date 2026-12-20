package org.ssmap

import java.text.Normalizer

private val accentMarks = Regex("\\p{M}+")

internal fun normalizeSportSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accentMarks, "").lowercase()
