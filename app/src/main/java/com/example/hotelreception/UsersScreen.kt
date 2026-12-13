package com.example.hotelreception

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

// =====================================================================
// ЭКРАН «ПОЛЬЗОВАТЕЛИ»: заявки на одобрение и назначение ролей. Только для IT-менеджера.
// Даже если сюда попадёт кто-то без права, он увидит отказ, а запись всё равно остановят
// проверка в AuthRepository и правила Firestore.
// =====================================================================

@Composable
fun UsersScreen(
    myUid: String,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: UsersViewModel = viewModel()
) {
    if (!hasPermission(Permission.MANAGE_USERS)) {
        EmptyState("Нет доступа: управлять пользователями может только IT-менеджер", modifier)
        return
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    MessageEffect(message, snackbarHostState, viewModel::consumeMessage)

    // Кому сейчас меняют роль (null = диалог закрыт)
    var editing by remember { mutableStateOf<UserProfile?>(null) }

    when (val current = state) {
        UsersUiState.Loading -> Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) { CircularProgressIndicator() }

        is UsersUiState.Error -> Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Не удалось загрузить", style = MaterialTheme.typography.titleMedium)
            Text(
                current.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        is UsersUiState.Success -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "pending-title") {
                Text(
                    "Ожидают одобрения: ${current.pending.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (current.pending.isEmpty()) {
                item(key = "pending-empty") {
                    Text("Новых заявок нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(items = current.pending, key = { "p-${it.uid}" }) { user ->
                UserCard(user = user, isMe = user.uid == myUid, onChangeRole = { editing = user })
            }

            item(key = "active-title") {
                Text(
                    "Пользователи с ролью: ${current.active.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(items = current.active, key = { "a-${it.uid}" }) { user ->
                UserCard(user = user, isMe = user.uid == myUid, onChangeRole = { editing = user })
            }
        }
    }

    editing?.let { user ->
        RoleDialog(
            user = user,
            onDismiss = { editing = null },
            onSave = { role ->
                viewModel.setRole(user, role)
                editing = null
            }
        )
    }
}

// Диалог выбора роли: роли списком по вертикали, у каждой короткое описание прав.
// Роль меняется только после нажатия «Сохранить», поэтому случайное касание ничего не меняет.
@Composable
private fun RoleDialog(user: UserProfile, onDismiss: () -> Unit, onSave: (Role) -> Unit) {
    // Для заявки роль ещё не выбрана, для остальных выбрана текущая
    var selected by remember(user.uid) { mutableStateOf(if (user.role == Role.PENDING) null else user.role) }
    val canSave = selected != null && selected != user.role

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Роль для ${user.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ROLE_OPTIONS.forEach { (role, description) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected == role, onClick = { selected = role })
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(selected = selected == role, onClick = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (role == Role.PENDING) "Без доступа" else role.title,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                // Самая сильная роль: предупреждаем прямо в диалоге
                if (selected == Role.IT_MANAGER) {
                    Text(
                        "Этот человек сможет менять роли всем, в том числе вам.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { selected?.let(onSave) }, enabled = canSave) {
                Text(if (user.role == Role.PENDING) "Одобрить" else "Сохранить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

private val ROLE_OPTIONS = listOf(
    Role.STAFF to "Брони, оплаты и кассовая смена",
    Role.ADMIN to "Всё, что у сотрудника, и ещё удаление броней и смен",
    Role.IT_MANAGER to "Пользователи и роли. Брони только для просмотра",
    Role.PENDING to "Доступ к приложению закрыт"
)

@Composable
private fun UserCard(user: UserProfile, isMe: Boolean, onChangeRole: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                user.name + if (isMe) " (это вы)" else "",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                user.email,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (user.role != Role.PENDING) {
                Text("Роль: ${user.role.title}", style = MaterialTheme.typography.bodyMedium)
            }
            // Свою роль менять нельзя: единственный IT-менеджер не должен случайно потерять доступ
            if (!isMe) {
                if (user.role == Role.PENDING) {
                    Button(onClick = onChangeRole, modifier = Modifier.fillMaxWidth()) { Text("Одобрить заявку") }
                } else {
                    OutlinedButton(onClick = onChangeRole, modifier = Modifier.fillMaxWidth()) { Text("Изменить роль") }
                }
            }
        }
    }
}
