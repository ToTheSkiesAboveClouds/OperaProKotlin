package com.example.hotelreception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

// =====================================================================
// ЭКРАН "КУРСЫ ВАЛЮТ": данные приходят с сервера через Retrofit.
// Экран ничего не знает про сеть: он подписан на состояние ViewModel и рисует один из трёх вариантов:
// загрузка, список (успех) или сообщение об ошибке с кнопкой «Повторить».
// =====================================================================

@Composable
fun RatesScreen(viewModel: RatesViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val current = state) {
        RatesUiState.Loading -> LoadingView(modifier)
        is RatesUiState.Error -> ErrorView(current.message, onRetry = { viewModel.refresh() }, modifier = modifier)
        is RatesUiState.Success -> RatesList(
            snapshot = current.snapshot,
            isRefreshing = current.isRefreshing,
            warning = current.warning,
            onRefresh = { viewModel.refresh() },
            modifier = modifier
        )
    }
}

@Composable
private fun LoadingView(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
        Text(
            "Загрузка курсов…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp)
        )
    }
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Не удалось загрузить курсы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        Button(onClick = onRetry) { Text("Повторить") }
    }
}

@Composable
private fun RatesList(
    snapshot: RatesSnapshot,
    isRefreshing: Boolean,
    warning: String?,
    onRefresh: () -> Unit,
    modifier: Modifier
) {
    // Сумма в тенге для конвертера (строка переживает поворот экрана)
    var amount by rememberSaveable { mutableStateOf("") }
    val amountValue = amount.toDoubleOrNull() ?: 0.0
    val uriHandler = LocalUriHandler.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Курс к тенге", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Обновлено: ${snapshot.updatedAt}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Проверено: ${formatClock(snapshot.fetchedAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onRefresh, enabled = !isRefreshing) { Text("Обновить") }
                }
                if (isRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (warning != null) {
                    // Обновить не удалось, но курсы из базы показываем (офлайн-режим)
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        "Показаны сохранённые курсы",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { new -> amount = new.filter { it.isDigit() || it == '.' }.take(12) },
                    label = { Text("Сумма в ₸ (необязательно)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Список валют. key = code: у каждой строки стабильный ключ
        items(items = snapshot.rates, key = { it.code }) { rate ->
            RateRow(rate = rate, amountKzt = amountValue)
        }

        item(key = "note") {
            Text(
                "Курсы на сервере обновляются раз в сутки",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item(key = "attribution") {
            // Бесплатный API требует ссылку на источник
            TextButton(
                onClick = { uriHandler.openUri("https://www.exchangerate-api.com") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Rates By Exchange Rate API", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RateRow(rate: CurrencyRate, amountKzt: Double) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(rate.code, fontWeight = FontWeight.SemiBold)
                Text(
                    rate.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${rate.unit} ${rate.code} = ${formatMoney(rate.kztPerUnit)} ₸",
                    fontWeight = FontWeight.Medium
                )
                // Если введена сумма в тенге, показываем, сколько это в этой валюте
                if (amountKzt > 0.0) {
                    val converted = amountKzt / rate.kztPerUnit * rate.unit
                    Text(
                        "≈ ${formatMoney(converted)} ${rate.code}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

// 1234.5 -> "1 234,50" (пробел между разрядами, запятая у дробной части)
fun formatMoney(value: Double): String = String.format(Locale("ru", "RU"), "%,.2f", value)

// Время последней проверки сервера на телефоне: "19:37"
fun formatClock(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
