package dev.sudopy.signalmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** Rows on one glass panel, under a title that TalkBack can jump to. */
@Composable
internal fun GlassGroup(title: Int?, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
    if (title != null) {
        Text(
            stringResource(title),
            Modifier.padding(horizontal = Dimens.spaceL).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
    GlassPanel(Modifier.fillMaxWidth()) { Column(content = content) }
}
