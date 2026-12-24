package dev.sudopy.signalmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import dev.sudopy.signalmap.data.Result

internal data class ResultStyle(
    val icon: ImageVector,
    val glyph: String,
    val fill: Color,
    val ink: Color,
    val darkFill: Color,
    val darkInk: Color,
)

private val GoodStyle = ResultStyle(
    Icons.Outlined.Check,
    "✓",
    Color(0xFFE0F3E8),
    Color(0xFF087853),
    Color(0xFF263C34),
    Color(0xFFA7E3C8),
)

private val MediumStyle = ResultStyle(
    Icons.Outlined.Remove,
    "−",
    Color(0xFFE5EFFB),
    Color(0xFF245990),
    Color(0xFF28394C),
    Color(0xFFB8D9FA),
)

private val WeakStyle = ResultStyle(
    Icons.Outlined.WarningAmber,
    "△",
    Color(0xFFFFF0D6),
    Color(0xFF945700),
    Color(0xFF3B3024),
    Color(0xFFF0C98F),
)

private val NoContactStyle = ResultStyle(
    Icons.Outlined.Close,
    "×",
    Color(0xFFFFE8EA),
    Color(0xFFB52F38),
    Color(0xFF402B30),
    Color(0xFFFFB8C3),
)

/** The colored result mark. The same colors and icons everywhere a result is shown or chosen. */
@Composable
internal fun ResultBadge(style: ResultStyle, size: Dp = Dimens.statusIcon) {
    val dark = LocalGlassFinish.current == DarkFinish
    Surface(
        shape = GlassControlShape,
        color = if (dark) style.darkFill else style.fill,
        contentColor = if (dark) style.darkInk else style.ink,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(style.icon, contentDescription = null)
        }
    }
}

internal val Result.style: ResultStyle
    get() = when (this) {
        Result.GOOD -> GoodStyle
        Result.MEDIUM -> MediumStyle
        Result.WEAK -> WeakStyle
        Result.NO_CONTACT -> NoContactStyle
    }
