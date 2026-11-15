package com.collective.app.ui.profile

import com.collective.app.ui.components.localizedError
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.PhoneNumberField
import com.collective.app.ui.components.PrimaryActionButton

@Composable
fun EditProfileScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onSaved()
    }

    DetailScaffold(
        title = stringResource(R.string.profile_edit_title),
        onBack = onBack,
        bottomBar = {
            if (!uiState.isLoading) {
                BottomActionBar {
                    PrimaryActionButton(
                        text = stringResource(R.string.action_save),
                        loading = uiState.isSaving,
                        onClick = viewModel::save,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) { padding ->
        if (uiState.isLoading) {
            FullScreenLoading(modifier = Modifier.padding(padding))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                OutlinedTextField(
                    value = uiState.firstName,
                    onValueChange = { value -> viewModel.onFieldChange { copy(firstName = value) } },
                    label = { Text(stringResource(R.string.register_first_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.lastName,
                    onValueChange = { value -> viewModel.onFieldChange { copy(lastName = value) } },
                    label = { Text(stringResource(R.string.register_last_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.university,
                    onValueChange = { value -> viewModel.onFieldChange { copy(university = value) } },
                    label = { Text(stringResource(R.string.register_university)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                PhoneNumberField(
                    value = uiState.phoneNumber,
                    onValueChange = { value -> viewModel.onFieldChange { copy(phoneNumber = value) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.skillsInput,
                    onValueChange = { value -> viewModel.onFieldChange { copy(skillsInput = value) } },
                    label = { Text(stringResource(R.string.profile_skills)) },
                    placeholder = { Text(stringResource(R.string.profile_skills_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (uiState.errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = localizedError(uiState.errorMessage.orEmpty()), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
