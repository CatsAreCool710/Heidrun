/*
 * HexDroidIRC - An IRC Client for Android
 * Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription

/**
 * For a box around a read-only dropdown field. Screen readers read it as a drop-down list
 * named [label] showing [value], instead of an edit box, and double-tapping runs [onToggle].
 * Touch and D-pad still reach the field inside.
 */
fun Modifier.dropdownSemantics(label: String, value: String, onToggle: () -> Unit): Modifier =
    clearAndSetSemantics {
        contentDescription = label
        stateDescription = value
        role = Role.DropdownList
        onClick { onToggle(); true }
    }
