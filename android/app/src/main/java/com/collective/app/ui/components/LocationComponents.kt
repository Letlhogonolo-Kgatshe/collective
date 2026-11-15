package com.collective.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import com.collective.app.data.model.LocationSuggestion

/**
 * One address-search result: the place's name on top ("Cavendish Square"),
 * where it is underneath ("Claremont, Cape Town"). Showing only the address
 * made different places look identical.
 */
@Composable
fun LocationSuggestionItem(suggestion: LocationSuggestion, onClick: () -> Unit) {
    DropdownMenuItem(
        leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null) },
        text = {
            Column {
                Text(
                    text = suggestion.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (suggestion.fullAddress.isNotBlank()) {
                    Text(
                        text = suggestion.fullAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        onClick = onClick,
    )
}
