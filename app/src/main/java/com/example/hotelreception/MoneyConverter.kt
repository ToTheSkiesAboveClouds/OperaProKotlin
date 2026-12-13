package com.example.hotelreception

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs

// =====================================================================
// КОНВЕРТАЦИЯ ПО ТАПУ НА ЦЕНУ.
// Гость на ресепшене спрашивает: «а сколько это в долларах?». Сотруднику не нужно идти во вкладку
// «Курсы валют» и считать на калькуляторе: достаточно нажать на сумму.
//  MoneyText: обычный текст суммы, но с подчёркиванием и нажатием.
//  CurrencyConverterSheet: нижняя панель с выбором валюты и результатом.
// Курсы берутся из Room (через RatesViewModel), поэтому конвертер работает и без интернета.
// =====================================================================

@Composable
fun MoneyText(
    amountKzt: Int,
    modifier: Modifier = Modifier,
    text: String = amountKzt.tenge(),   // можно передать свой текст, например "+5 000 ₸"
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current
) {
    // Ноль конвертировать нечего: показываем обычный текст без нажатия
    if (amountKzt == 0) {
        Text(text = text, modifier = modifier, color = color, fontWeight = fontWeight, style = style)
        return
    }

    var open by rememberSaveable { mutableStateOf(false) }

    Text(
        text = text,
        modifier = modifier
            .clickable(onClickLabel = tr("Показать в другой валюте")) { open = true }
            .padding(vertical = 4.dp),   // padding после clickable: область нажатия становится больше
        color = color,
        fontWeight = fontWeight,
        style = style.copy(textDecoration = TextDecoration.Underline)
    )

    if (open) {
        CurrencyConverterSheet(amountKzt = amountKzt, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyConverterSheet(
    amountKzt: Int,
    onDismiss: () -> Unit,
    viewModel: RatesViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Цена в другой валюте", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(amountKzt.tenge(), style = MaterialTheme.typography.titleLarge)

            // Те же три состояния, что на экране курсов: загрузка, успех, ошибка
            when (val current = state) {
                RatesUiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                    Text("Загрузка курсов…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                is RatesUiState.Error -> {
                    Text(current.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { viewModel.refresh() }) { Text("Повторить") }
                }

                is RatesUiState.Success -> ConverterBody(
                    snapshot = current.snapshot,
                    amountKzt = amountKzt,
                    warning = current.warning
                )
            }
        }
    }
}

@Composable
private fun ConverterBody(snapshot: RatesSnapshot, amountKzt: Int, warning: String?) {
    // Выбранная валюта переживает поворот экрана. Если её нет в списке, берём первую.
    var code by rememberSaveable { mutableStateOf("USD") }
    val rate = snapshot.rates.firstOrNull { it.code == code } ?: snapshot.rates.first()

    // Выбор валюты: строка чипов, которую можно листать вбок
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        snapshot.rates.forEach { item ->
            FilterChip(
                selected = item.code == rate.code,
                onClick = { code = item.code },
                label = { Text(item.code) }
            )
        }
    }

    // Формула: тенге / (тенге за unit единиц) * unit. Знак (долг или возврат) возвращаем в конце.
    val converted = abs(amountKzt) / rate.kztPerUnit * rate.unit
    val sign = if (amountKzt < 0) "−" else ""
    Text(
        "≈ $sign${formatMoney(converted)} ${rate.code}",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        "${rate.unit} ${rate.code} = ${formatMoney(rate.kztPerUnit)} ₸ · ${rate.name}",
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        "Курс обновлён: ${snapshot.updatedAt}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (warning != null) {
        // Сеть недоступна: считаем по сохранённому курсу (офлайн-режим)
        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Text(
            "Показаны сохранённые курсы",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Text(
        "Курс справочный: банк или касса могут применить свой",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
