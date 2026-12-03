package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.ui.screens.CredentialListScreen
import com.example.ui.state.CredentialFilterEngine
import com.example.ui.state.CredentialSortOrder
import com.example.ui.state.VaultUiState
import com.example.ui.theme.VaultScanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CredentialListFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleCredentials = listOf(
        CredentialRecord(
            id = 1L,
            title = "GitHub",
            username = "dev@acme.io",
            password = "Strong#Password1",
            website = "github.com",
            category = CredentialCategory.DEVELOPER,
            updatedAt = 100L
        ),
        CredentialRecord(
            id = 2L,
            title = "Chase",
            username = "alex@example.com",
            password = "Bank#Password99",
            website = "chase.com",
            category = CredentialCategory.FINANCE,
            updatedAt = 300L
        ),
        CredentialRecord(
            id = 3L,
            title = "GitHub",
            username = "personal@gmail.com",
            password = "Personal#Key2026",
            website = "github.com",
            category = CredentialCategory.DEVELOPER,
            updatedAt = 200L
        )
    )

    @Test
    fun filterEngineFiltersAndSortsByServiceName() {
        val services = CredentialFilterEngine.extractServiceOptions(sampleCredentials)
        assertEquals(2, services.size)
        assertEquals("Chase", services[0].serviceName)
        assertEquals(1, services[0].count)
        assertEquals("GitHub", services[1].serviceName)
        assertEquals(2, services[1].count)

        val githubOnly = CredentialFilterEngine.filterAndSort(
            credentials = sampleCredentials,
            searchQuery = "",
            selectedServiceName = "GitHub",
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_ASC
        )
        assertEquals(2, githubOnly.size)
        assertEquals("dev@acme.io", githubOnly[0].username)

        val searchChase = CredentialFilterEngine.filterAndSort(
            credentials = sampleCredentials,
            searchQuery = "chas",
            selectedServiceName = null,
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_ASC
        )
        assertEquals(1, searchChase.size)
        assertEquals("Chase", searchChase.first().title)
    }

    @Test
    fun credentialListScreenSearchesAndFiltersByServiceChip() {
        var copiedUser: String? = null
        var copiedPass: String? = null

        composeTestRule.setContent {
            var searchQuery by remember { mutableStateOf("") }
            var selectedService by remember { mutableStateOf<String?>(null) }

            val services = remember { CredentialFilterEngine.extractServiceOptions(sampleCredentials) }
            val filtered = remember(searchQuery, selectedService) {
                CredentialFilterEngine.filterAndSort(
                    credentials = sampleCredentials,
                    searchQuery = searchQuery,
                    selectedServiceName = selectedService,
                    selectedCategory = null,
                    favoritesOnly = false,
                    sortOrder = CredentialSortOrder.SERVICE_ASC
                )
            }

            VaultScanTheme {
                CredentialListScreen(
                    uiState = VaultUiState(
                        credentials = sampleCredentials,
                        filteredCredentials = filtered,
                        searchQuery = searchQuery,
                        selectedServiceName = selectedService,
                        availableServices = services,
                        sortOrder = CredentialSortOrder.SERVICE_ASC
                    ),
                    onSearchQueryChange = { searchQuery = it },
                    onServiceNameSelected = { selectedService = it },
                    onSortOrderChanged = {},
                    onCategorySelected = {},
                    onToggleFavoritesOnly = {},
                    onClearFilters = {
                        searchQuery = ""
                        selectedService = null
                    },
                    onCredentialClick = {},
                    onCopyUsername = { copiedUser = it.username },
                    onCopyPassword = { copiedPass = it.password },
                    onToggleFavorite = {},
                    onAddManualClick = {},
                    onGoToScanner = {},
                    onLockVaultClick = {}
                )
            }
        }

        // Verify LazyColumn displays stored credentials and dedicated quick-copy buttons
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("credentials_lazy_column").assertIsDisplayed()
        composeTestRule.onNodeWithTag("credential_card_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("credential_card_2").assertIsDisplayed()

        // Tap quick-copy buttons for username and password on list item
        composeTestRule.onNodeWithTag("copy_username_button_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("dev@acme.io", copiedUser)

        composeTestRule.onNodeWithTag("copy_password_button_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Strong#Password1", copiedPass)

        // Tap service-name filter chip for Chase
        composeTestRule.onNodeWithTag("service_chip_chase").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("credential_card_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("credential_card_1").assertDoesNotExist()

        // Reset filter and type "GitHub" into search bar
        composeTestRule.onNodeWithTag("service_chip_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vault_search_input").performTextInput("GitHub")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("credential_card_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("credential_card_3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("credential_card_2").assertDoesNotExist()
        composeTestRule.onNodeWithText("Showing 2 of 3 credentials • Service A–Z").assertIsDisplayed()
    }
}
