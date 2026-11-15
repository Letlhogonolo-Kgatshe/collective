package com.collective.app.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.collective.app.R
import com.collective.app.util.PhoneCheck
import com.collective.app.util.SaPhoneNumbers

/**
 * Phone input that only accepts what a phone number can contain (digits and
 * a leading +), and says as you type whose number it is - "Vodacom number" -
 * or why it isn't valid once enough digits are in.
 */
@Composable
fun PhoneNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val check = SaPhoneNumbers.check(value)
    val digitCount = value.count { it.isDigit() }
    // Don't shout "wrong length" at someone halfway through typing.
    val showError = check is PhoneCheck.Invalid && value.isNotBlank() && digitCount >= 10
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(SaPhoneNumbers.sanitizeInput(it)) },
        label = { Text(stringResource(R.string.register_phone)) },
        placeholder = { Text("082 123 4567") },
        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
        singleLine = true,
        isError = showError,
        supportingText = {
            when {
                check is PhoneCheck.Valid -> Text(
                    text = stringResource(
                        R.string.phone_network_detected,
                        check.national,
                        check.networks.joinToString(" / ") { it.displayName },
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                )
                showError && check is PhoneCheck.Invalid -> Text(localizedError(SaPhoneNumbers.errorMessage(check.reason)))
                else -> Text(stringResource(R.string.phone_hint))
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = modifier,
    )
}
