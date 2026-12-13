@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.hotelreception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

// =====================================================================
// КОРЕНЬ ПРИЛОЖЕНИЯ: решает, что показать, по состоянию сессии.
//   Loading             проверяем вход
//   Guest               гость: только курсы валют и форма входа
//   SignedIn            вошёл: всё приложение отеля (права зависят от роли)
//   ProfileUnavailable  вошёл, но профиль не загрузить и в кэше его нет
// =====================================================================

@Composable
fun AppRoot() {
    // Firebase не настроен (в проекте нет google-services.json): показываем, что делать
    if (!AuthRepository.isAvailable) {
        FirebaseNotConfiguredScreen()
        return
    }
    val authViewModel: AuthViewModel = viewModel()
    val session by authViewModel.session.collectAsStateWithLifecycle()

    when (val current = session) {
        SessionState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        SessionState.Guest -> GuestShell(authViewModel)

        is SessionState.SignedIn ->
            if (current.profile.role == Role.PENDING) {
                // Заявка отправлена, но роли ещё нет: рабочие экраны закрыты.
                // Экран сам сменится, когда IT-менеджер назначит роль (профиль обновляется из Firestore).
                PendingApprovalScreen(user = current.profile, onSignOut = authViewModel::signOut)
            } else {
                CompositionLocalProvider(LocalRole provides current.profile.role) {
                    HotelScreen(user = current.profile, onSignOut = authViewModel::signOut)
                }
            }

        is SessionState.ProfileUnavailable -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            Text("Профиль не загружен", style = MaterialTheme.typography.titleMedium)
            Text(current.message, color = MaterialTheme.colorScheme.error)
            Button(onClick = authViewModel::retryProfile) { Text("Повторить") }
            OutlinedButton(onClick = authViewModel::signOut) { Text("Выйти") }
        }
    }
}

// Оболочка гостя: три вкладки. Гость не видит ни броней, ни счетов, но может смотреть
// каталог номеров с ценами, курсы валют (с конвертацией по тапу на цену) и войти.
@Composable
private fun GuestShell(authViewModel: AuthViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            HotelTopBar(
                title = when (tab) {
                    0 -> "Номера и цены"
                    1 -> "Курсы валют"
                    else -> "Вход"
                },
                isHome = false,
                onBack = null
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(HotelIcons.Hotel, contentDescription = "Номера") },
                    label = { Text("Номера", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(HotelIcons.Money, contentDescription = "Курсы") },
                    label = { Text("Курсы", maxLines = 1) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(HotelIcons.Person, contentDescription = "Вход") },
                    label = { Text("Вход", maxLines = 1) }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> RoomCatalogScreen()
                1 -> {
                    val ratesViewModel: RatesViewModel = viewModel()
                    RatesScreen(viewModel = ratesViewModel)
                }
                else -> AuthScreen(viewModel = authViewModel)
            }
        }
    }
}

// Подсказка, когда нет личного файла Firebase
@Composable
private fun FirebaseNotConfiguredScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Text("Firebase не настроен", style = MaterialTheme.typography.titleLarge)
        Text(
            "Положите свой файл google-services.json в папку app/ и пересоберите проект. Подробности в README.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Экран ожидания: аккаунт создан, но роли ещё нет. Показываем, что происходит и что делать дальше.
@Composable
private fun PendingApprovalScreen(user: UserProfile, onSignOut: () -> Unit) {
    Scaffold(
        topBar = { HotelTopBar(title = "Ожидание одобрения", isHome = false, onBack = null) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
        ) {
            // Круглый значок сверху
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(88.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = HotelIcons.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Заявка отправлена",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(user.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    user.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Три шага: что уже сделано и что будет дальше
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StepRow(done = true, text = "Аккаунт создан")
                    StepRow(done = false, text = "IT-менеджер проверяет заявку")
                    StepRow(done = false, text = "Назначается роль, и приложение откроется само")
                }
            }

            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Выйти") }
        }
    }
}

@Composable
private fun StepRow(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = CircleShape,
            color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (done) {
                    Icon(
                        imageVector = HotelIcons.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
