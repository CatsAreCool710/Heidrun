/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package fail.terrible.dev.heidrun.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider

/** A row read as [label], then maybe more after a comma, as the kit's rows are. */
fun hasRowWords(label: String): SemanticsMatcher = SemanticsMatcher("read as \"$label\"") { node ->
    node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.any { it == label || it.startsWith("$label, ") } == true
}

/** The row read as [label]. */
fun SemanticsNodeInteractionsProvider.onRow(label: String): SemanticsNodeInteraction = onNode(hasRowWords(label))

/** Something read with [words] among them, on a row or text. */
fun hasWords(words: String): SemanticsMatcher =
    androidx.compose.ui.test.hasText(words, substring = true) or androidx.compose.ui.test.hasContentDescription(words, substring = true)
