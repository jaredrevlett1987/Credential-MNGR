package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object VaultRoute

@Serializable
data object ScannerRoute

@Serializable
data object SecurityRoute

@Serializable
data class CredentialDetailRoute(val credentialId: Long)

@Serializable
data class CredentialEditorRoute(val credentialId: Long = 0L)

@Serializable
data object CameraCaptureRoute
