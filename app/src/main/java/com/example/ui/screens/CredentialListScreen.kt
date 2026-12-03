package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.ui.components.CredentialCard
import com.example.ui.components.categoryIcon
import com.example.ui.state.CredentialSortOrder
import com.example.ui.state.ServiceFilterOption
import com.example.ui.state.VaultUiState

/**
 * Primary screen displaying all locally encrypted credentials in a Compose [LazyColumn],
 * with live search by service name/username/domain, dynamic service-name filter chips and
 * dropdown picker, service-name sorting (A–Z / Z–A / Recent), and category/pinned filters.
 */
@Composable
fun CredentialListScreen(
    uiState: VaultUiState,
    onSearchQueryChange: (String) -> Unit,
    onServiceNameSelected: (String?) -> Unit,
    onSortOrderChanged: (CredentialSortOrder) -> Unit,
    onCategorySelected: (CredentialCategory?) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onClearFilters: () -> Unit,
    onCredentialClick: (Long) -> Unit,
    onCopyUsername: (CredentialRecord) -> Unit,
    onCopyPassword: (CredentialRecord) -> Unit,
    onToggleFavorite: (CredentialRecord) -> Unit,
    onAddManualClick: () -> Unit,
    onGoToScanner: () -> Unit,
    onLockVaultClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showServiceDropdown by remember { mutableStateOf(false) }

    val hasActiveFilter = uiState.searchQuery.isNotBlank() ||
        uiState.selectedServiceName != null ||
        uiState.selectedCategory != null ||
        uiState.favoritesOnly

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddManualClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add Entry") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_credential_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("credentials_lazy_column"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    CredentialListHeader(
                        totalCount = uiState.credentials.size,
                        hygieneScore = uiState.auditSummary.hygieneScore,
                        pinLockEnabled = uiState.securitySettings.pinLockEnabled,
                        onLockVaultClick = onLockVaultClick,
                        onQuickScanClick = onGoToScanner
                    )
                }

                // Search by service name / username / domain + Sort button
                item(key = "search_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.vault_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_search_input")
                        )

                        Box {
                            Surface(
                                onClick = { showSortMenu = true },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (uiState.sortOrder != CredentialSortOrder.RECENT)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("sort_order_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Sort credentials",
                                        tint = if (uiState.sortOrder != CredentialSortOrder.RECENT)
                                            MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                CredentialSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = { Text(order.label) },
                                        trailingIcon = if (uiState.sortOrder == order) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            showSortMenu = false
                                            onSortOrderChanged(order)
                                        },
                                        modifier = Modifier.testTag("sort_option_${order.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Dedicated Filter by Service Name bar (chips + full service dropdown)
                if (uiState.availableServices.isNotEmpty()) {
                    item(key = "service_filter_section") {
                        ServiceNameFilterSection(
                            services = uiState.availableServices,
                            selectedServiceName = uiState.selectedServiceName,
                            dropdownExpanded = showServiceDropdown,
                            onDropdownExpandedChange = { showServiceDropdown = it },
                            onServiceNameSelected = onServiceNameSelected
                        )
                    }
                }

                // Category & Pinned filters
                if (uiState.credentials.isNotEmpty()) {
                    item(key = "category_filters") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = uiState.selectedCategory == null && !uiState.favoritesOnly,
                                    onClick = {
                                        onCategorySelected(null)
                                        if (uiState.favoritesOnly) onToggleFavoritesOnly()
                                    },
                                    label = {
                                        Text("${stringResource(R.string.vault_all_categories)} (${uiState.credentials.size})")
                                    },
                                    modifier = Modifier.testTag("filter_chip_all")
                                )
                            }

                            item {
                                FilterChip(
                                    selected = uiState.favoritesOnly,
                                    onClick = onToggleFavoritesOnly,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(R.string.vault_favorites_only)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    ),
                                    modifier = Modifier.testTag("filter_chip_pinned")
                                )
                            }

                            items(CredentialCategory.entries) { category ->
                                val count = uiState.categoryCounts[category] ?: 0
                                FilterChip(
                                    selected = uiState.selectedCategory == category,
                                    onClick = {
                                        onCategorySelected(
                                            if (uiState.selectedCategory == category) null else category
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = categoryIcon(category),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (count > 0) "${category.displayName} ($count)"
                                            else category.displayName
                                        )
                                    },
                                    modifier = Modifier.testTag("filter_chip_${category.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Active Filter Result Count & Reset Bar
                if (uiState.credentials.isNotEmpty() && (hasActiveFilter || uiState.sortOrder != CredentialSortOrder.RECENT)) {
                    item(key = "active_filter_summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.vault_showing_results,
                                    uiState.filteredCredentials.size,
                                    uiState.credentials.size
                                ) + " • ${uiState.sortOrder.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("filter_results_count")
                            )

                            if (hasActiveFilter) {
                                TextButton(
                                    onClick = onClearFilters,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("reset_active_filters_button")
                                ) {
                                    Text("Reset")
                                }
                            }
                        }
                    }
                }

                // Credential Items / Empty States
                if (uiState.credentials.isEmpty()) {
                    item(key = "empty_vault") {
                        VaultEmptyStateCard(
                            onStartScan = onGoToScanner,
                            onAddManual = onAddManualClick
                        )
                    }
                } else if (uiState.filteredCredentials.isEmpty()) {
                    item(key = "no_matches") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.vault_no_matches),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        if (uiState.selectedServiceName != null) {
                                            append("Service: ${uiState.selectedServiceName}")
                                        }
                                        if (uiState.searchQuery.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Query: \"${uiState.searchQuery.trim()}\"")
                                        }
                                    }.ifBlank { "Try adjusting your active filters." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                TextButton(
                                    onClick = onClearFilters,
                                    modifier = Modifier.testTag("clear_filters_button")
                                ) {
                                    Text(stringResource(R.string.vault_clear_filters))
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = uiState.filteredCredentials,
                        key = { it.id }
                    ) { record ->
                        CredentialCard(
                            record = record,
                            onClick = { onCredentialClick(record.id) },
                            onCopyUsername = { onCopyUsername(record) },
                            onCopyPassword = { onCopyPassword(record) },
                            onToggleFavorite = { onToggleFavorite(record) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceNameFilterSection(
    services: List<ServiceFilterOption>,
    selectedServiceName: String?,
    dropdownExpanded: Boolean,
    onDropdownExpandedChange: (Boolean) -> Unit,
    onServiceNameSelected: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FilterList,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.vault_filter_by_service),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                TextButton(
                    onClick = { onDropdownExpandedChange(true) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("service_dropdown_button")
                ) {
                    Text(
                        text = selectedServiceName ?: "${services.size} services",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { onDropdownExpandedChange(false) }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.vault_all_services)) },
                        trailingIcon = if (selectedServiceName == null) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        onClick = {
                            onDropdownExpandedChange(false)
                            onServiceNameSelected(null)
                        },
                        modifier = Modifier.testTag("service_dropdown_all")
                    )

                    services.forEach { option ->
                        val isSelected = selectedServiceName.equals(option.serviceName, ignoreCase = true)
                        DropdownMenuItem(
                            text = { Text("${option.serviceName} (${option.count})") },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null,
                            onClick = {
                                onDropdownExpandedChange(false)
                                onServiceNameSelected(if (isSelected) null else option.serviceName)
                            },
                            modifier = Modifier.testTag(
                                "service_dropdown_${option.serviceName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                            )
                        )
                    }
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("service_filter_chips_row")
        ) {
            item(key = "service_all") {
                FilterChip(
                    selected = selectedServiceName == null,
                    onClick = { onServiceNameSelected(null) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.vault_all_services)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("service_chip_all")
                )
            }

            items(
                items = services,
                key = { "service_${it.serviceName.lowercase()}" }
            ) { option ->
                val selected = selectedServiceName.equals(option.serviceName, ignoreCase = true)
                val sanitizedTag = option.serviceName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                FilterChip(
                    selected = selected,
                    onClick = {
                        onServiceNameSelected(if (selected) null else option.serviceName)
                    },
                    label = {
                        Text(
                            if (option.count > 1) "${option.serviceName} (${option.count})"
                            else option.serviceName
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("service_chip_$sanitizedTag")
                )
            }
        }
    }
}

@Composable
private fun CredentialListHeader(
    totalCount: Int,
    hygieneScore: Int,
    pinLockEnabled: Boolean,
    onLockVaultClick: () -> Unit,
    onQuickScanClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.vault_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.tagline_encrypted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (pinLockEnabled) {
                IconButton(
                    onClick = onLockVaultClick,
                    modifier = Modifier.testTag("vault_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = stringResource(R.string.cd_lock_vault),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.vault_item_count, totalCount),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (totalCount == 0) "Hardware Keystore Ready"
                            else "Hygiene Score $hygieneScore% • Offline Local DB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TextButton(
                    onClick = onQuickScanClick,
                    modifier = Modifier.testTag("header_quick_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan")
                }
            }
        }
    }
}

@Composable
private fun VaultEmptyStateCard(
    onStartScan: () -> Unit,
    onAddManual: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_vault_1795298747791),
                contentDescription = stringResource(R.string.cd_empty_vault),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.vault_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.vault_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onStartScan,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_start_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.vault_cta_scan))
                }

                OutlinedButton(
                    onClick = onAddManual,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_add_manual_button")
                ) {
                    Text(stringResource(R.string.vault_cta_manual))
                }
            }
        }
    }
}
