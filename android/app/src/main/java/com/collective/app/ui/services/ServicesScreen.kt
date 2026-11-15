package com.collective.app.ui.services

import androidx.compose.material.icons.filled.Storefront
import com.collective.app.ui.components.EmptyState
import com.collective.app.ui.components.SkeletonList
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.ui.components.CollectiveFilterChip
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.ServiceCard
import com.collective.app.ui.components.categoryLabelRes

@Composable
fun ServicesScreen(
    onOpenService: (String) -> Unit,
    onCreateService: () -> Unit,
    viewModel: ServicesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { viewModel.onScreenShown() }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateService,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_offer_service)) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Text(
                text = stringResource(R.string.services_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.services_search_placeholder), maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_cancel))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )

            // Scrolls sideways: the six categories don't fit one row on a
            // phone, and used to be cut off (worse in Afrikaans/Setswana).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                viewModel.categories.forEach { category ->
                    CollectiveFilterChip(
                        label = stringResource(categoryLabelRes(category)),
                        selected = uiState.selectedCategory == category,
                        onClick = { viewModel.onCategorySelected(category) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            when {
                uiState.isLoading && uiState.services.isEmpty() -> SkeletonList(rowHeight = 150.dp)
                uiState.errorMessage != null && uiState.services.isEmpty() ->
                    ErrorState(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::loadServices)
                uiState.services.isEmpty() -> {
                    val filtering = uiState.searchQuery.isNotBlank() || uiState.selectedCategory != "all"
                    EmptyState(
                        icon = Icons.Filled.Storefront,
                        title = stringResource(if (filtering) R.string.services_empty_filtered_title else R.string.services_empty_title),
                        message = stringResource(if (filtering) R.string.services_empty_filtered_body else R.string.services_empty_body),
                        actionLabel = stringResource(R.string.action_offer_service),
                        onAction = onCreateService,
                    )
                }
                else -> LazyColumn(
                    // Bottom padding keeps the last card clear of the FAB.
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uiState.services, key = { it.serviceId }) { service ->
                        ServiceCard(service = service, onClick = { onOpenService(service.serviceId) })
                    }
                }
            }
        }
    }
}
