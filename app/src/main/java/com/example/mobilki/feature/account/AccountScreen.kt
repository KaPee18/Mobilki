package com.example.mobilki.feature.account

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun AccountScreen(state: AccountUiState, onSignIn: (String, String) -> Unit,
    onRegister: (String, String) -> Unit, onReset: (String) -> Unit,
    onSignOut: () -> Unit, onImport: () -> Unit, onBack: () -> Unit,
    onSendVerification: () -> Unit = {}, onCheckVerification: () -> Unit = {}) {
    var email by rememberSaveable { mutableStateOf("") }
    // Passwords are kept only in memory and never saved in the activity state.
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var registering by rememberSaveable { mutableStateOf(false) }
    val user = state.account.user
    LaunchedEffect(user?.uid) { password = ""; showPassword = false }
    LazyColumn(Modifier.fillMaxSize().testTag("account-screen"), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            TextButton(onClick = onBack) { Text("‹ Wróć") }
            Text("Konto", style = MaterialTheme.typography.headlineLarge)
            Text("Twoje ulubione, dostępne po zalogowaniu na innym urządzeniu.")
        }
        if (!state.account.configured) {
            item {
                Text("Logowanie czeka na konfigurację Firebase", style = MaterialTheme.typography.titleLarge)
                Text("Dodaj plik app/google-services.json, włącz logowanie e-mail/hasło i bazę Firestore. Instrukcję znajdziesz w docs/FIREBASE.md projektu.")
                Text("Możesz korzystać z aplikacji i lokalnych ulubionych bez logowania.")
            }
        } else if (user != null && !user.emailVerified) {
            item {
                Text("Potwierdź adres e-mail", style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("verification-required"))
                Text(user.email ?: "Twój adres", modifier = Modifier.testTag("verification-email"))
                Text("Otwórz wiadomość od naszej aplikacji i kliknij link potwierdzający. Jeśli jej nie widzisz, sprawdź folder Spam lub wyślij link ponownie.")
                Text("Ulubione konta będą dostępne po potwierdzeniu adresu. Do tego czasu korzystasz z lokalnej listy na tym urządzeniu.")
            }
            item {
                Button(onClick = onCheckVerification, enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth().testTag("check-verification")) { Text("Sprawdź potwierdzenie") }
                OutlinedButton(onClick = onSendVerification, enabled = !state.busy && state.resendSeconds == 0,
                    modifier = Modifier.fillMaxWidth().testTag("resend-verification")) {
                    Text(if (state.resendSeconds > 0) "Wyślij ponownie za ${state.resendSeconds} s" else "Wyślij link ponownie")
                }
            }
            item { TextButton(onClick = onSignOut, enabled = !state.busy,
                modifier = Modifier.testTag("sign-out")) { Text("Wyloguj się") } }
        } else if (user != null) {
            item {
                Text("Zalogowano", style = MaterialTheme.typography.titleLarge)
                Text(user.email ?: "Twoje konto", modifier = Modifier.testTag("account-email"))
                Text("Ulubione drużyny i rozgrywki zapisują się na tym koncie. Listy innych kont są oddzielne.")
                state.account.syncMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
            item {
                OutlinedButton(onClick = onImport, enabled = !state.busy, modifier = Modifier.fillMaxWidth().testTag("import-favorites")) {
                    Text("Skopiuj lokalne ulubione na konto")
                }
                Text("Dodaje drużyny i rozgrywki z tego urządzenia, zachowując obecne ulubione konta.", style = MaterialTheme.typography.bodySmall)
            }
            item { Button(onClick = onSignOut, enabled = !state.busy, modifier = Modifier.testTag("sign-out")) { Text("Wyloguj się") } }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(selected = !registering, onClick = { registering = false }, label = { Text("Logowanie") })
                    FilterChip(selected = registering, onClick = { registering = true }, label = { Text("Rejestracja") })
                }
                OutlinedTextField(email, onValueChange = { email = it }, label = { Text("E-mail") }, singleLine = true,
                    enabled = !state.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("login-email"))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(password, onValueChange = { password = it }, label = { Text("Hasło") }, singleLine = true,
                    enabled = !state.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Ukryj" else "Pokaż") } },
                    modifier = Modifier.fillMaxWidth().testTag("login-password"))
                if (registering) Text("Minimum 6 znaków. Projekt może wymagać silniejszego hasła.", style = MaterialTheme.typography.bodySmall)
            }
            item {
                Button(onClick = { if (registering) onRegister(email, password) else onSignIn(email, password) },
                    enabled = !state.busy && email.isNotBlank() && password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("submit-login")) { Text(if (registering) "Utwórz konto" else "Zaloguj się") }
                TextButton(onClick = { onReset(email) }, enabled = !state.busy && email.isNotBlank()) { Text("Nie pamiętam hasła") }
            }
        }
        item {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.message?.let { Text(it, modifier = Modifier.testTag("account-message")) }
        }
    }
}
