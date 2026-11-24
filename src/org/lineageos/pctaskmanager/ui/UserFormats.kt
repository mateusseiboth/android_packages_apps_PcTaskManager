package org.lineageos.pctaskmanager.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import org.lineageos.pctaskmanager.core.Formats

/** Number formats in the user's language, renewed when the language changes. */
@Composable
fun rememberFormats(): Formats {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { Formats(locale) }
}
