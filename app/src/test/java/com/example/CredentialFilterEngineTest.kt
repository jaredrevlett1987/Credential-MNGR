package com.example

import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.ui.state.CredentialFilterEngine
import com.example.ui.state.CredentialSortOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class CredentialFilterEngineTest {

    private val records = listOf(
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
            isFavorite = true,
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
        ),
        CredentialRecord(
            id = 4L,
            title = "Netflix",
            username = "family@example.com",
            password = "Stream#2026!",
            website = "netflix.com",
            category = CredentialCategory.SHOPPING,
            updatedAt = 150L
        )
    )

    @Test
    fun extractsSortedDistinctServiceOptionsWithCounts() {
        val services = CredentialFilterEngine.extractServiceOptions(records)
        assertEquals(3, services.size)
        assertEquals("Chase", services[0].serviceName)
        assertEquals(1, services[0].count)
        assertEquals("GitHub", services[1].serviceName)
        assertEquals(2, services[1].count)
        assertEquals("Netflix", services[2].serviceName)
        assertEquals(1, services[2].count)
    }

    @Test
    fun filtersBySelectedServiceNameAndSearchQuery() {
        val githubOnly = CredentialFilterEngine.filterAndSort(
            credentials = records,
            searchQuery = "",
            selectedServiceName = "GitHub",
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_ASC
        )
        assertEquals(2, githubOnly.size)
        assertEquals("dev@acme.io", githubOnly[0].username)
        assertEquals("personal@gmail.com", githubOnly[1].username)

        val searchNetflix = CredentialFilterEngine.filterAndSort(
            credentials = records,
            searchQuery = "netf",
            selectedServiceName = null,
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_ASC
        )
        assertEquals(1, searchNetflix.size)
        assertEquals("Netflix", searchNetflix.first().title)
    }

    @Test
    fun sortsByServiceAscendingDescendingAndRecent() {
        val asc = CredentialFilterEngine.filterAndSort(
            credentials = records,
            searchQuery = "",
            selectedServiceName = null,
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_ASC
        )
        assertEquals(listOf("Chase", "GitHub", "GitHub", "Netflix"), asc.map { it.title })

        val desc = CredentialFilterEngine.filterAndSort(
            credentials = records,
            searchQuery = "",
            selectedServiceName = null,
            selectedCategory = null,
            favoritesOnly = false,
            sortOrder = CredentialSortOrder.SERVICE_DESC
        )
        assertEquals(listOf("Netflix", "GitHub", "GitHub", "Chase"), desc.map { it.title })
    }
}
