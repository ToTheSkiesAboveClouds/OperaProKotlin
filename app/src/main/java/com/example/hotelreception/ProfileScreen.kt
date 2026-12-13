package com.example.hotelreception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// =====================================================================
// ЭКРАН "ПРОФИЛЬ": карточка сотрудника и разделы для работы.
// Сюда вынесено всё, что не нужно на главной: кассовая смена и справочник сотрудника.
// Здесь же показан вошедший пользователь, его роль и кнопка выхода.
// Экран только показывает состояние и сообщает о нажатиях (state hoisting).
// =====================================================================

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    user: UserProfile,
    onSignOut: () -> Unit,
    onOpenShift: () -> Unit,
    onOpenStaffInfo: () -> Unit,
    onOpenUsers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shift = state.shift

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        UserCard(name = user.name, role = user.role.title, email = user.email)

        ProfileItem(
            icon = HotelIcons.Payments,
            title = "Кассовая смена",
            subtitle = if (shift == null) {
                "Смена не открыта: оплаты не принимаются"
            } else {
                "Смена №${shift.id} открыта · ожидается ${shift.expectedCash.tenge()}"
            },
            warning = shift == null,
            onClick = onOpenShift
        )
        ProfileItem(
            icon = HotelIcons.Book,
            title = "Справочник сотрудника",
            subtitle = "Телефоны отделов и инструкции по работе",
            onClick = onOpenStaffInfo
        )
        NotificationSettingsCard()
        // Раздел виден только тем, у кого есть право управлять пользователями (IT-менеджер)
        if (hasPermission(Permission.MANAGE_USERS)) {
            ProfileItem(
                icon = HotelIcons.Person,
                title = "Пользователи",
                subtitle = "Заявки на одобрение и роли сотрудников",
                onClick = onOpenUsers
            )
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
    }
}

// Карточка пользователя: круг с первой буквой имени, имя и должность
@Composable
private fun UserCard(name: String, role: String, email: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    role,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// Нажимаемая строка-раздел: заголовок, пояснение и стрелка
@Composable
private fun ProfileItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    warning: Boolean = false
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Значок слева помогает быстро найти раздел
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
