package mk.rapportino.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.SignIn
import mk.rapportino.app.ui.PrimaryButton
import mk.rapportino.app.ui.SecondaryButton
import mk.rapportino.app.ui.theme.Palette

private const val MIN_PASSWORD = 8

/** Same codes as Accounts.Occupations on the server. */
private val occupations = listOf(
    "electrician" to R.string.occupation_electrician,
    "plumber" to R.string.occupation_plumber,
    "heating_cooling" to R.string.occupation_heating_cooling,
    "painter" to R.string.occupation_painter,
    "tiler" to R.string.occupation_tiler,
    "carpenter" to R.string.occupation_carpenter,
    "builder" to R.string.occupation_builder,
    "other" to R.string.occupation_other,
)

fun occupationLabel(code: String): Int? = occupations.firstOrNull { it.first == code }?.second

/** Shown only until the first log in; after that the phone stays logged in. */
@Composable
fun SignInScreens(vm: AppViewModel) {
    var registering by rememberSaveable { mutableStateOf(false) }
    val state by vm.signIn.collectAsStateWithLifecycle()
    val show = { register: Boolean ->
        vm.clearSignInError()
        registering = register
    }
    BackHandler(enabled = registering) { show(false) }
    if (registering) {
        RegisterScreen(state, vm::register, onLogIn = { show(false) })
    } else {
        LogInScreen(state, vm::logIn, onRegister = { show(true) })
    }
}

@Composable
private fun LogInScreen(state: SignIn, onLogIn: (String, String) -> Unit, onRegister: () -> Unit) {
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    // What is still missing, said only after a tap: a button that does nothing looks broken.
    var missing by remember { mutableStateOf<String?>(null) }
    val send = {
        missing = if (login.isBlank() || password.isEmpty()) "login_missing" else null
        if (missing == null) onLogIn(login.trim(), password)
    }

    Form(stringResource(R.string.log_in_title)) {
        Field(
            label = stringResource(R.string.field_login),
            value = login,
            onChange = { login = it },
            keyboard = KeyboardType.Email, // has both digits and @
            autofill = ContentType.Username + ContentType.PhoneNumber + ContentType.EmailAddress,
        )
        PasswordField(password, { password = it }, ContentType.Password, onDone = send)
        ErrorText(missing ?: state.error)
        PrimaryButton(
            text = stringResource(if (state.working) R.string.please_wait else R.string.log_in),
            onClick = send,
            modifier = Modifier.fillMaxWidth(),
            container = if (state.working) Palette.AccentDim else Palette.Accent,
        )
        Text(stringResource(R.string.forgot_password), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        Text(
            stringResource(R.string.no_account_yet),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 16.dp),
        )
        SecondaryButton(stringResource(R.string.create_account), onRegister, Modifier.fillMaxWidth())
    }
}

@Composable
private fun RegisterScreen(state: SignIn, onRegister: (String, String, String, String, String) -> Unit, onLogIn: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var occupation by rememberSaveable { mutableStateOf("electrician") }
    var password by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf<String?>(null) }
    val error = missing ?: state.error
    val send = {
        missing = when {
            name.isBlank() -> "name_invalid"
            phone.isBlank() -> "phone_missing"
            password.length < MIN_PASSWORD -> "password_invalid"
            else -> null
        }
        if (missing == null) onRegister(name.trim(), phone.trim(), email.trim(), password, occupation)
    }

    Form(stringResource(R.string.create_account)) {
        Field(
            label = stringResource(R.string.field_name),
            value = name,
            onChange = { name = it },
            capitalization = KeyboardCapitalization.Words,
            autofill = ContentType.PersonFullName,
            error = error.takeIf { it == "name_invalid" },
        )
        Field(
            label = stringResource(R.string.field_phone),
            value = phone,
            onChange = { phone = it },
            keyboard = KeyboardType.Phone,
            hint = stringResource(R.string.field_phone_hint),
            autofill = ContentType.NewUsername + ContentType.PhoneNumber,
            error = error.takeIf { it == "phone_missing" || it == "phone_invalid" || it == "phone_taken" },
        )
        Field(
            label = stringResource(R.string.field_email_optional),
            value = email,
            onChange = { email = it },
            keyboard = KeyboardType.Email,
            autofill = ContentType.EmailAddress,
            error = error.takeIf { it == "email_invalid" || it == "email_taken" },
        )
        PasswordField(
            password,
            { password = it },
            ContentType.NewPassword,
            hint = stringResource(R.string.field_password_hint, MIN_PASSWORD),
            onDone = send,
        )
        Text(stringResource(R.string.field_occupation), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        OccupationPicker(occupation) { occupation = it }
        // Shown by the button too: the field with the problem may be scrolled out of sight.
        ErrorText(error)
        PrimaryButton(
            text = stringResource(if (state.working) R.string.please_wait else R.string.create_account),
            onClick = send,
            modifier = Modifier.fillMaxWidth(),
            container = if (state.working) Palette.AccentDim else Palette.Accent,
        )
        TextButton(onClick = onLogIn, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.have_account), style = MaterialTheme.typography.labelLarge, color = Palette.Ink)
        }
    }
}

@Composable
private fun Form(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Paper)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = Palette.Accent)
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

/** [autofill] is only for the user's own details; leave it out for anyone else's. */
@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    autofill: ContentType? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    hint: String? = null,
    error: String? = null,
    hidden: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onDone: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics { autofill?.let { contentType = it } },
            singleLine = true,
            isError = error != null,
            textStyle = MaterialTheme.typography.bodyLarge,
            shape = RoundedCornerShape(12.dp),
            trailingIcon = trailing,
            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = capitalization,
                autoCorrectEnabled = false,
                keyboardType = keyboard,
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Palette.Card,
                unfocusedContainerColor = Palette.Card,
                errorContainerColor = Palette.Card,
                focusedBorderColor = Palette.Ink,
                unfocusedBorderColor = Palette.Muted,
            ),
        )
        if (error != null) {
            ErrorText(error)
        } else if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    autofill: ContentType,
    hint: String? = null,
    onDone: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    Field(
        label = stringResource(R.string.field_password),
        value = value,
        onChange = onChange,
        autofill = autofill,
        keyboard = KeyboardType.Password,
        hint = hint,
        hidden = !shown,
        trailing = {
            TextButton(onClick = { shown = !shown }, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(
                    stringResource(if (shown) R.string.password_hide else R.string.password_show),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = Palette.Ink,
                )
            }
        },
        onDone = onDone,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OccupationPicker(chosen: String, onChoose: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        occupations.forEach { (code, label) ->
            val isChosen = code == chosen
            Surface(
                onClick = { onChoose(code) },
                shape = RoundedCornerShape(12.dp),
                color = if (isChosen) Palette.Ink else Palette.Card,
                contentColor = if (isChosen) Palette.Card else Palette.Ink,
                border = BorderStroke(2.dp, if (isChosen) Palette.Ink else Palette.Line),
                modifier = Modifier.semantics { selected = isChosen },
            ) {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun ErrorText(code: String?) {
    if (code == null) return
    val text = when (code) {
        "wrong_login" -> stringResource(R.string.error_wrong_login)
        "too_many_attempts" -> stringResource(R.string.error_too_many_attempts)
        "login_missing" -> stringResource(R.string.error_login_missing)
        "name_invalid" -> stringResource(R.string.error_name)
        "client_name_missing" -> stringResource(R.string.error_client_name)
        "phone_missing" -> stringResource(R.string.error_phone_missing)
        "phone_invalid" -> stringResource(R.string.error_phone)
        "phone_taken" -> stringResource(R.string.error_phone_taken)
        "email_invalid" -> stringResource(R.string.error_email)
        "email_taken" -> stringResource(R.string.error_email_taken)
        "password_invalid" -> stringResource(R.string.error_password, MIN_PASSWORD)
        "offline" -> stringResource(R.string.error_offline)
        else -> stringResource(R.string.error_unknown)
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Palette.Error)
}
