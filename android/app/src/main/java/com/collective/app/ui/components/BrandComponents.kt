package com.collective.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.collective.app.R
import com.collective.app.ui.theme.CollectiveCoral
import com.collective.app.ui.theme.CollectiveEmber
import com.collective.app.ui.theme.CollectiveMint
import com.collective.app.ui.theme.CollectiveOrange
import com.collective.app.ui.theme.asText
import com.collective.app.ui.theme.CollectiveSky
import com.collective.app.ui.theme.CollectiveViolet

/**
 * The Collective mark: two hands clasping - students helping students - the
 * same artwork as the launcher icon (res/drawable-nodpi/collective_logo.png),
 * on a white tile so the black hands read on any background.
 */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 48.dp, background: Color = Color.White) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.collective_logo),
            contentDescription = null,
            modifier = Modifier.size(size * 0.86f),
        )
    }
}

/** Mark + "Collective" in the heavy brand weight. [onBrandColor] for use on top of [HeroHeader]. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, markSize: Dp = 36.dp, onBrandColor: Boolean = false) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        BrandMark(size = markSize)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (onBrandColor) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The solid violet panel at the top of Login and Home - Collective's signature
 * surface. Content inside it should use white text.
 */
@Composable
fun HeroHeader(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        content = content,
    )
}

/** The colour that stands for a booking status, everywhere it appears. */
@Composable
fun statusColor(status: String): Color = when (status) {
    "Pending" -> CollectiveEmber
    "Accepted" -> CollectiveMint
    "Completed" -> CollectiveSky
    "Declined" -> CollectiveCoral
    else -> MaterialTheme.colorScheme.outline
}

/**
 * Booking status as an outlined pill in its own colour (orange pending,
 * green accepted, blue completed, red declined), so a list of bookings can
 * be scanned at a glance - the look of the order lists in delivery apps.
 * The bright hue draws the border and tint; the text uses its readable tone
 * (asText), so it passes 4.5:1 on the light theme too.
 */
@Composable
fun StatusPill(status: String, label: String = status, modifier: Modifier = Modifier) {
    val color = statusColor(status)
    val textColor = color.asText()
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        )
    }
}

private data class CategoryStyle(val icon: ImageVector, val color: Color)

private fun categoryStyle(category: String): CategoryStyle = when (category) {
    "academic" -> CategoryStyle(Icons.Filled.School, CollectiveViolet)
    "tech" -> CategoryStyle(Icons.Filled.Computer, CollectiveSky)
    "creative" -> CategoryStyle(Icons.Filled.Brush, CollectiveOrange)
    "errands" -> CategoryStyle(Icons.Filled.ShoppingBag, CollectiveMint)
    else -> CategoryStyle(Icons.Filled.Category, CollectiveEmber)
}

/** Rounded tile with the category's icon and colour - the leading visual on service cards. */
@Composable
fun CategoryTile(category: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val style = categoryStyle(category)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(style.color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(style.icon, contentDescription = null, tint = style.color.asText(), modifier = Modifier.size(size * 0.5f))
    }
}

/** Category label tinted in the category's own colour. */
@Composable
fun CategoryLabel(category: String, label: String, modifier: Modifier = Modifier) {
    val color = categoryStyle(category).color
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f), modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color.asText(),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
