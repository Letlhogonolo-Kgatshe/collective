package com.collective.app.ui.services

import com.collective.app.ui.components.localizedError
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.remote.dto.CreateServiceRequest
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.PrimaryActionButton
import com.collective.app.ui.components.categoryLabelRes
import com.collective.app.util.Constants
import com.collective.app.util.Resource
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateServiceScreen(
    onBack: () -> Unit,
    onServiceCreated: () -> Unit,
    /** Set when editing an existing listing: the form loads it and Save updates it. */
    editServiceId: String? = null,
    viewModel: ServicesViewModel = hiltViewModel(),
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(Constants.SERVICE_CATEGORIES.first { it != "all" }) }
    var price by remember { mutableStateOf("") }
    var availability by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoadingExisting by remember { mutableStateOf(editServiceId != null) }

    // Edit service: fill the form with the listing as it is now.
    LaunchedEffect(editServiceId) {
        val id = editServiceId ?: return@LaunchedEffect
        when (val result = viewModel.getService(id)) {
            is Resource.Success -> result.data.let { service ->
                title = service.title
                description = service.description
                category = service.category
                price = if (service.price % 1.0 == 0.0) service.price.toLong().toString() else service.price.toString()
                availability = service.availability
            }
            is Resource.Error -> errorMessage = result.message
            Resource.Loading -> Unit
        }
        isLoadingExisting = false
    }

    // Hoisted: stringResource cannot be called from the onClick lambda.
    val fillAllFieldsMessage = stringResource(R.string.error_fill_all_fields)

    val submit: () -> Unit = submit@{
        val priceValue = price.toDoubleOrNull()
        if (title.isBlank() || description.isBlank() || priceValue == null || availability.isBlank()) {
            errorMessage = fillAllFieldsMessage
            return@submit
        }
        isSubmitting = true
        errorMessage = null
        scope.launch {
            val request = CreateServiceRequest(
                title = title.trim(),
                description = description.trim(),
                category = category,
                price = priceValue,
                availability = availability.trim(),
            )
            val result = if (editServiceId != null) {
                viewModel.updateService(editServiceId, request)
            } else {
                viewModel.createService(request)
            }
            isSubmitting = false
            when (result) {
                is Resource.Success -> onServiceCreated()
                is Resource.Error -> errorMessage = result.message
                Resource.Loading -> Unit
            }
        }
    }

    DetailScaffold(
        title = stringResource(if (editServiceId != null) R.string.services_edit_title else R.string.services_create_title),
        onBack = onBack,
        // Save lives in the sticky bottom bar, so it's reachable without
        // scrolling and stays above the keyboard.
        bottomBar = {
            BottomActionBar {
                PrimaryActionButton(
                    text = stringResource(R.string.action_save),
                    loading = isSubmitting || isLoadingExisting,
                    onClick = submit,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.services_field_title)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(stringResource(R.string.services_field_description)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.services_field_category), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            // Wraps onto a second line instead of running off the screen.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Constants.SERVICE_CATEGORIES.filter { it != "all" }.forEach { c ->
                    FilterChip(
                        selected = category == c,
                        onClick = { category = c },
                        label = { Text(stringResource(categoryLabelRes(c))) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = price,
                onValueChange = { value -> if (value.all { it.isDigit() || it == '.' }) price = value },
                label = { Text(stringResource(R.string.services_field_price)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = availability,
                onValueChange = { availability = it },
                label = { Text(stringResource(R.string.services_field_availability)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = localizedError(errorMessage.orEmpty()), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
