package com.collective.app.ui.reviews

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.R
import com.collective.app.data.model.Review
import com.collective.app.data.repository.UserRepository
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.ReviewCard
import com.collective.app.ui.components.StarRow
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewsUiState(
    val isLoading: Boolean = true,
    val reviews: List<Review> = emptyList(),
    val errorMessage: String? = null,
) {
    val average: Double get() = if (reviews.isEmpty()) 0.0 else reviews.map { it.stars }.average()
}

@HiltViewModel
class ReviewsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userRepository: UserRepository,
) : ViewModel() {
    private val userId: String = checkNotNull(savedStateHandle["userId"])

    private val _uiState = MutableStateFlow(ReviewsUiState())
    val uiState: StateFlow<ReviewsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = when (val result = userRepository.reviewsFor(userId)) {
                is Resource.Success -> ReviewsUiState(isLoading = false, reviews = result.data)
                is Resource.Error -> ReviewsUiState(isLoading = false, errorMessage = result.message)
                Resource.Loading -> _uiState.value
            }
        }
    }
}

/** Custom feature: written reviews - everything said about one provider or driver. */
@Composable
fun ReviewsScreen(
    name: String,
    onBack: () -> Unit,
    viewModel: ReviewsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    DetailScaffold(title = stringResource(R.string.reviews_title, name), onBack = onBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            uiState.isLoading -> FullScreenLoading(modifier)
            uiState.errorMessage != null -> ErrorState(uiState.errorMessage.orEmpty(), onRetry = viewModel::load, modifier = modifier)
            uiState.reviews.isEmpty() -> ErrorState(stringResource(R.string.reviews_none_yet), modifier = modifier)
            else -> LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text("%.1f".format(uiState.average), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            StarRow(uiState.average.toInt(), size = 20)
                            Text(
                                stringResource(R.string.reviews_count, uiState.reviews.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(uiState.reviews, key = { it.bookingId }) { ReviewCard(it) }
            }
        }
    }
}
