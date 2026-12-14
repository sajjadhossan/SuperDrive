package com.sajjadhossan.superdrive.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sajjadhossan.superdrive.R
import java.util.Locale

fun Country.displayName(): String =
    Locale.Builder().setRegion(iso2).build().getDisplayCountry()

fun Country.flagEmoji(): String = iso2.map { char ->
    String(Character.toChars(0x1F1E6 + (char - 'A')))
}.joinToString("")

fun defaultCountry(): Country {
    val region = Locale.getDefault().country
    return countries.firstOrNull { it.iso2 == region }
        ?: countries.firstOrNull { it.iso2 == "US" }
        ?: countries.first()
}

@Composable
fun CountrySelector(
    country: Country,
    modifier: Modifier = Modifier,
    onCountrySelected: (Country) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = modifier.clickable { open = true },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(country.flagEmoji())
            Spacer(Modifier.width(6.dp))
            Text("+${country.dialCode}", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
    }
    if (open) {
        CountryPickerDialog(
            onDismiss = { open = false },
            onSelect = {
                onCountrySelected(it)
                open = false
            },
        )
    }
}

@Composable
private fun CountryPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (Country) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember { countries.map { it to it.displayName() }.sortedBy { it.second } }
    val filtered = remember(query) {
        if (query.isBlank()) {
            all
        } else {
            all.filter { (country, name) ->
                name.contains(query, ignoreCase = true) ||
                    country.dialCode.startsWith(query.trimStart('+')) ||
                    country.iso2.equals(query, ignoreCase = true)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    stringResource(R.string.country_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.country_search_hint)) },
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(
                        stringResource(R.string.country_none_found),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(filtered, key = { it.first.iso2 }) { (country, name) ->
                            ListItem(
                                headlineContent = { Text(name) },
                                leadingContent = { Text(country.flagEmoji()) },
                                trailingContent = {
                                    Text(
                                        "+${country.dialCode}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                modifier = Modifier.clickable { onSelect(country) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }
            }
        }
    }
}
