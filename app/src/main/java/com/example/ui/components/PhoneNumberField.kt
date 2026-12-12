package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.DateFormatUtils

@Composable
fun PhoneNumberField(
    countryCode: String,
    phoneDigits: String,
    onCountryCodeChange: (String) -> Unit,
    onPhoneDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.login_mobile_label),
    placeholder: String = stringResource(R.string.phone_placeholder),
    isError: Boolean = false,
    supportingText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    testTag: String = "phone_number_input"
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val maxDigits = remember(countryCode) {
        val expected = DateFormatUtils.supportedCountryCodes
            .firstOrNull { it.code == countryCode }?.expectedDigits
        expected ?: (14 - countryCode.length + 1).coerceAtLeast(10)
    }

    OutlinedTextField(
        value = phoneDigits,
        onValueChange = { raw ->
            onPhoneDigitsChange(raw.filter(Char::isDigit).take(maxDigits))
        },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clickable { menuExpanded = true }
                            .testTag("${testTag}_country_picker")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = countryCode,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = stringResource(R.string.cd_select_country_code),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DateFormatUtils.supportedCountryCodes.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCountryCodeChange(option.code)
                                    val newMax = option.expectedDigits ?: 10
                                    if (phoneDigits.length > newMax) {
                                        onPhoneDigitsChange(phoneDigits.take(newMax))
                                    }
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
        },
        trailingIcon = {
            if (phoneDigits.isNotEmpty()) {
                IconButton(
                    onClick = { onPhoneDigitsChange("") },
                    modifier = Modifier.testTag("${testTag}_clear")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.cd_clear_phone)
                    )
                }
            }
        },
        isError = isError,
        supportingText = supportingText?.let { msg -> { Text(msg) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Phone,
            imeAction = imeAction
        ),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
