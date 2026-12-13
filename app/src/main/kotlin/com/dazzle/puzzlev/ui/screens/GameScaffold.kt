package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Shared frame for every puzzle screen: no back button, the puzzle name centered (tap it for the
 * game-details pop-up), saved-hints access on the left and the pause button on the right.
 * Future puzzle types use this same scaffold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScaffold(
    title: String,
    onTitleClick: (() -> Unit)?,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = if (onTitleClick != null) "$title ▾" else title,
                        modifier = Modifier
                            .clickable(enabled = onTitleClick != null) { onTitleClick?.invoke() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                },
                navigationIcon = leading,
                actions = trailing
            )
        },
        content = { inner -> content(inner) }
    )
}
