package dev.sudopy.signalmap.check

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.NoticeBar

/** The newest message of the survey, with Undo when it tells about a saved or a deleted check. */
@Composable
internal fun SurveyNotice(survey: SurveyModel, onUndo: (Undo) -> Unit, modifier: Modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(vertical = Dimens.spaceS)) {
    val notice = survey.notice ?: return
    Box(modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL), contentAlignment = Alignment.Center) {
        NoticeBar(
            text = notice.text(),
            lasting = notice.lasting,
            action = stringResource(R.string.undo).takeIf { notice.undo != null },
            onAction = { notice.undo?.let(onUndo) },
            onTimeout = survey::clearNotice,
        )
    }
}
