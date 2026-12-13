package com.example.hotelreception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// =====================================================================
// ЭКРАН ВХОДА И РЕГИСТРАЦИИ (одна форма с переключателем).
// Поля хранятся здесь, а проверка, запрос и ошибки живут во ViewModel.
// Пароли держим в remember, а не в rememberSaveable: они не попадают в сохранённое состояние экрана.
// =====================================================================

@Composable
fun AuthScreen(viewModel: AuthViewModel, modifier: Modifier = Modifier) {
    val form by viewModel.form.collectAsStateWithLifecycle()

    var isSignUp by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (isSignUp) "Регистрация сотрудника" else "Вход для сотрудников",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )

        if (isSignUp) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(50); viewModel.clearError() },
                label = { Text("Имя") },
                singleLine = true,
                enabled = !form.busy,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it.take(100); viewModel.clearError() },
            label = { Text("Email") },
            singleLine = true,
            enabled = !form.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it.take(64); viewModel.clearError() },
            label = { Text("Пароль") },
            singleLine = true,
            enabled = !form.busy,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            supportingText = if (isSignUp) {
                { Text("От 8 символов, буквы и цифры") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
        if (isSignUp) {
            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it.take(64); viewModel.clearError() },
                label = { Text("Повторите пароль") },
                singleLine = true,
                enabled = !form.busy,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        }
        TextButton(onClick = { showPassword = !showPassword }) {
            Text(if (showPassword) "Скрыть пароль" else "Показать пароль")
        }

        // Ошибка проверки или сервера (понятным текстом)
        if (form.error != null) {
            Text(form.error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Button(
            onClick = {
                if (isSignUp) viewModel.signUp(name, email, password, confirm)
                else viewModel.signIn(email, password)
            },
            enabled = !form.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (form.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Подождите…")
                }
            } else {
                Text(if (isSignUp) "Зарегистрироваться" else "Войти")
            }
        }

        TextButton(
            onClick = { isSignUp = !isSignUp; password = ""; confirm = ""; viewModel.clearError() },
            enabled = !form.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isSignUp) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
        }
    }
}
