package com.example.hotelreception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// =====================================================================
// ЭКРАН "СПРАВОЧНИК СОТРУДНИКА": всё, что нужно в работе.
//  - кнопка на телефоны отделов (экран ContactsScreen)
//  - кнопка на курсы валют (данные с сервера, экран RatesScreen)
//  - короткие инструкции: как выполнять основные операции в этом приложении
// Инструкции лежат в списке Manuals ниже. Чтобы добавить новую, достаточно добавить элемент в список.
// =====================================================================

data class Manual(val title: String, val steps: List<String>)

val Manuals = listOf(
    Manual(
        title = "Как заселить гостя",
        steps = listOf(
            "Откройте бронь: Брони → Arrivals.",
            "Проверьте, что назначен номер и он чистый (Clean или Inspected).",
            "Загрузите скан паспорта: без него заселить нельзя.",
            "Нажмите «Заселить»."
        )
    ),
    Manual(
        title = "Как выселить гостя",
        steps = listOf(
            "Откройте бронь из списка In-house и нажмите «Биллинг».",
            "Проверьте баланс. Больше 0: гость должен, меньше 0: у него предоплата.",
            "Нажмите «Закрыть баланс», чтобы принять оплату или вернуть деньги.",
            "Когда баланс 0, нажмите «Выселить». Номер станет Dirty."
        )
    ),
    Manual(
        title = "Как принять оплату",
        steps = listOf(
            "Откройте смену: Профиль → Кассовая смена. Без открытой смены оплата не принимается.",
            "В биллинге брони нажмите «Принять оплату».",
            "Введите сумму и выберите способ оплаты.",
            "Оплата сразу попадёт в итоги смены."
        )
    ),
    Manual(
        title = "Как закрыть смену",
        steps = listOf(
            "Откройте Профиль → Кассовая смена и нажмите «Закрыть смену».",
            "Пересчитайте наличные в кассе и введите сумму.",
            "Если есть разница с ожидаемой суммой, напишите причину.",
            "Итоги сохранятся в истории смен, их можно посмотреть позже."
        )
    )
)

@Composable
fun StaffInfoScreen(
    onOpenContacts: () -> Unit,
    onOpenRates: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Какая инструкция раскрыта (хранится номером, переживает поворот экрана)
    var expanded by rememberSaveable { mutableStateOf(-1) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "contacts") {
            Card(onClick = onOpenContacts, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = HotelIcons.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Телефоны отделов", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Внутренние номера для связи",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item(key = "rates") {
            Card(onClick = onOpenRates, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = HotelIcons.Money,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Курсы валют", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Актуальные курсы к тенге для гостей",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item(key = "manuals-title") {
            Text(
                "Инструкции",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(items = Manuals.withIndex().toList(), key = { it.value.title }) { (index, manual) ->
            ManualCard(
                manual = manual,
                expanded = expanded == index,
                onToggle = { expanded = if (expanded == index) -1 else index }
            )
        }
    }
}

@Composable
private fun ManualCard(manual: Manual, expanded: Boolean, onToggle: () -> Unit) {
    Card(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    manual.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleMedium)
            }
            if (expanded) {
                // Номер и текст шага в разных Text: так текст шага переводится по словарю целиком
                manual.steps.forEachIndexed { i, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium)
                        Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
