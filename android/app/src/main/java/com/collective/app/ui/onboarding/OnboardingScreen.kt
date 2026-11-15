package com.collective.app.ui.onboarding

import com.collective.app.ui.theme.asText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.R
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.ui.components.Wordmark
import com.collective.app.ui.theme.CollectiveEmber
import com.collective.app.ui.theme.CollectiveMint
import com.collective.app.ui.theme.CollectiveViolet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    fun finish(then: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.setOnboardingDone(true)
            then()
        }
    }
}

private data class IntroPage(val icon: ImageVector, val color: Color, val titleRes: Int, val bodyRes: Int)

private val pages = listOf(
    IntroPage(Icons.Filled.Storefront, CollectiveViolet, R.string.intro_services_title, R.string.intro_services_body),
    IntroPage(Icons.Filled.DirectionsCar, CollectiveMint, R.string.intro_rides_title, R.string.intro_rides_body),
    IntroPage(Icons.Filled.Bolt, CollectiveEmber, R.string.intro_points_title, R.string.intro_points_body),
)

/**
 * First-run introduction: three swipeable pages (services, safe lifts,
 * points and badges), with Skip and Next / Get started. Shown once before
 * Login on a new install; Settings -> About can replay it.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == pages.lastIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wordmark(markSize = 32.dp, modifier = Modifier.weight(1f))
            if (!isLast) {
                TextButton(onClick = { viewModel.finish(onFinished) }) { Text(stringResource(R.string.intro_skip)) }
            }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            val page = pages[index]
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .clip(CircleShape)
                        .background(page.color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(page.icon, contentDescription = null, tint = page.color.asText(), modifier = Modifier.size(72.dp))
                }
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    stringResource(page.titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(page.bodyRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Page dots.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(pages.size) { index ->
                val selected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(width = if (selected) 24.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }

        Button(
            onClick = {
                if (isLast) viewModel.finish(onFinished)
                else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(if (isLast) R.string.intro_get_started else R.string.intro_next))
        }
    }
}
