package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.data.model.ScanSourceType
import com.example.ui.components.PasswordStrengthBar
import com.example.ui.components.categoryIcon
import com.example.ui.theme.CredentialMonoStyle

data class ManualEntryValidationResult(
    val serviceError: Boolean = false,
    val usernameError: Boolean = false,
    val passwordError: Boolean = false
) {
    val isValid: Boolean get() = !serviceError && !usernameError && !passwordError
}

data class ServicePresetTemplate(
    val serviceName: String,
    val website: String,
    val category: CredentialCategory
)

object ManualEntryValidator {
    val quickTemplates: List<ServicePresetTemplate> = listOf(
        ServicePresetTemplate("GitHub", "github.com", CredentialCategory.DEVELOPER),
        ServicePresetTemplate("Google", "accounts.google.com", CredentialCategory.PERSONAL),
        ServicePresetTemplate("Chase", "chase.com", CredentialCategory.FINANCE),
        ServicePresetTemplate("Home Wi-Fi", "", CredentialCategory.WIFI),
        ServicePresetTemplate("Work VPN", "", CredentialCategory.WORK),
        ServicePresetTemplate("Amazon", "amazon.com", CredentialCategory.SHOPPING),
        ServicePresetTemplate("Netflix", "netflix.com", CredentialCategory.SHOPPING)
    )

    fun validate(
        serviceName: String,
        username: String,
        password: String,
        isEditingExisting: Boolean
    ): ManualEntryValidationResult {
        val missingService = serviceName.isBlank()
        val missingUsername = if (isEditingExisting) {
            username.isBlank() && password.isBlank()
        } else {
            username.isBlank()
        }
        val missingPassword = if (isEditingExisting) {
            false
        } else {
            password.isBlank()
        }
        return ManualEntryValidationResult(
            serviceError = missingService,
            usernameError = missingUsername,
            passwordError = missingPassword
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialEditorScreen(
    credentialId: Long,
    loadCredential: suspend (Long) -> CredentialRecord?,
    onGeneratePassword: () -> String,
    onSave: (CredentialRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val isEditMode = credentialId > 0L

    var existingRecord by remember { mutableStateOf<CredentialRecord?>(null) }
    var serviceName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(CredentialCategory.PERSONAL) }
    var notes by remember { mutableStateOf("") }
    var isFavorite by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(!isEditMode) }

    var validation by remember { mutableStateOf(ManualEntryValidationResult()) }

    LaunchedEffect(credentialId) {
        if (credentialId > 0L) {
            val loaded = loadCredential(credentialId)
            if (loaded != null) {
                existingRecord = loaded
                serviceName = loaded.title
                username = loaded.username
                password = loaded.password
                website = loaded.website
                category = loaded.category
                notes = loaded.notes
                isFavorite = loaded.isFavorite
                showPassword = false
            }
        }
    }

    fun submitForm() {
        val result = ManualEntryValidator.validate(
            serviceName = serviceName,
            username = username,
            password = password,
            isEditingExisting = isEditMode
        )
        validation = result
        if (!result.isValid) return

        val base = existingRecord
        val recordToSave = if (base != null) {
            base.copy(
                title = serviceName.trim(),
                username = username.trim(),
                password = password.trim(),
                website = website.trim(),
                category = category,
                notes = notes.trim(),
                isFavorite = isFavorite
            )
        } else {
            CredentialRecord(
                title = serviceName.trim(),
                username = username.trim(),
                password = password.trim(),
                website = website.trim(),
                category = category,
                notes = notes.trim(),
                sourceType = ScanSourceType.MANUAL,
                sourceLabel = "Manual Entry",
                isFavorite = isFavorite
            )
        }
        onSave(recordToSave)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isEditMode) R.string.editor_edit_title
                            else R.string.editor_new_title
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isEditMode) {
                    // Direct manual entry privacy banner
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.editor_manual_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.editor_manual_banner_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Quick service templates row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.editor_quick_services),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                items = ManualEntryValidator.quickTemplates,
                                key = { it.serviceName }
                            ) { template ->
                                val tag = template.serviceName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                AssistChip(
                                    onClick = {
                                        serviceName = template.serviceName
                                        website = template.website
                                        category = template.category
                                        validation = validation.copy(serviceError = false)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = categoryIcon(template.category),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(template.serviceName) },
                                    modifier = Modifier.testTag("editor_template_$tag")
                                )
                            }
                        }
                    }
                }

                // Core Required Fields Card: Service Name, Username, Password
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.editor_section_core),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = serviceName,
                            onValueChange = {
                                serviceName = it
                                if (validation.serviceError && it.isNotBlank()) {
                                    validation = validation.copy(serviceError = false)
                                }
                            },
                            label = { Text(stringResource(R.string.field_service)) },
                            placeholder = { Text("e.g., GitHub, Home Wi-Fi, Work VPN") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Apps,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            isError = validation.serviceError,
                            supportingText = if (validation.serviceError) {
                                {
                                    Text(
                                        text = stringResource(R.string.error_service_required),
                                        modifier = Modifier.testTag("editor_service_error")
                                    )
                                }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_title_input")
                        )

                        OutlinedTextField(
                            value = username,
                            onValueChange = {
                                username = it
                                if (validation.usernameError && it.isNotBlank()) {
                                    validation = validation.copy(usernameError = false)
                                }
                            },
                            label = { Text(stringResource(R.string.field_username)) },
                            placeholder = { Text("name@domain.com, handle, or SSID") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            isError = validation.usernameError,
                            supportingText = if (validation.usernameError) {
                                {
                                    Text(
                                        text = stringResource(R.string.error_username_required),
                                        modifier = Modifier.testTag("editor_username_error")
                                    )
                                }
                            } else null,
                            singleLine = true,
                            textStyle = CredentialMonoStyle,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_username_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    if (validation.passwordError && it.isNotBlank()) {
                                        validation = validation.copy(passwordError = false)
                                    }
                                },
                                label = { Text(stringResource(R.string.field_password)) },
                                placeholder = { Text("Enter or generate a strong password") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                isError = validation.passwordError,
                                supportingText = if (validation.passwordError) {
                                    {
                                        Text(
                                            text = stringResource(R.string.error_password_required),
                                            modifier = Modifier.testTag("editor_password_error")
                                        )
                                    }
                                } else null,
                                singleLine = true,
                                textStyle = CredentialMonoStyle,
                                visualTransformation = if (showPassword) VisualTransformation.None
                                else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { focusManager.clearFocus() }
                                ),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.testTag("editor_toggle_password")
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Filled.VisibilityOff
                                            else Icons.Filled.Visibility,
                                            contentDescription = stringResource(R.string.cd_toggle_visibility)
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_password_input")
                            )

                            PasswordStrengthBar(password = password)

                            OutlinedButton(
                                onClick = {
                                    password = onGeneratePassword()
                                    showPassword = true
                                    validation = validation.copy(passwordError = false)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("generate_password_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_generate_password))
                            }
                        }
                    }
                }

                // Optional Organization & Notes Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.editor_section_optional),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = website,
                            onValueChange = { website = it },
                            label = { Text(stringResource(R.string.field_website)) },
                            placeholder = { Text("github.com") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            singleLine = true,
                            textStyle = CredentialMonoStyle,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_website_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.field_category),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CredentialCategory.entries) { item ->
                                    FilterChip(
                                        selected = category == item,
                                        onClick = { category = item },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = categoryIcon(item),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(item.displayName) },
                                        modifier = Modifier.testTag("editor_category_${item.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = if (isFavorite) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.editor_pin_favorite),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.editor_pin_favorite_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = isFavorite,
                                onCheckedChange = { isFavorite = it },
                                modifier = Modifier.testTag("editor_favorite_switch")
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(stringResource(R.string.field_notes)) },
                            placeholder = { Text("Recovery codes, security questions, or PIN hints") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_notes_input")
                        )
                    }
                }

                // Primary Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier
                            .weight(0.36f)
                            .height(52.dp)
                            .testTag("editor_cancel_button")
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }

                    Button(
                        onClick = ::submitForm,
                        modifier = Modifier
                            .weight(0.64f)
                            .height(52.dp)
                            .testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_save))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
