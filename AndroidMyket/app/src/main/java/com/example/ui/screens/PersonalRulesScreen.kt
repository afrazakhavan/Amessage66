package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SenderRuleEntity
import com.example.data.local.UserSettings
import com.example.data.model.FilterStrictness
import com.example.data.model.RuleConflictItem
import com.example.data.model.RuleConflictSeverity
import com.example.data.model.SenderRuleType
import com.example.domain.classifier.AdvancedRuleEngine
import com.example.domain.classifier.CompoundRuleSpec
import com.example.domain.classifier.CompoundSenderMode
import com.example.domain.classifier.IranianEntityMetadata
import com.example.sms.DeviceContact
import com.example.ui.components.SetDialogImeResize
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance

private enum class RuleFilterTab(val titleFa: String, val ruleType: SenderRuleType?) {
    ALL("همه", null),
    WHITELIST("لیست سفید", SenderRuleType.WHITELIST),
    BLACKLIST("لیست سیاه", SenderRuleType.BLACKLIST),
    KEYWORD_BLOCK("کلمات مسدود", SenderRuleType.KEYWORD_BLOCK),
    PREFIX_BLOCK("پیش‌شماره/کشور", SenderRuleType.PREFIX_BLOCK),
    REGEX_COMPOUND("ترکیبی/Regex", SenderRuleType.REGEX_COMPOUND)
}

private enum class RuleContactPickerTarget {
    SINGLE_RULE,
    BATCH_WHITELIST,
    BATCH_BLACKLIST
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun PersonalRulesScreen(
    rules: List<SenderRuleEntity>,
    settings: UserSettings,
    contacts: List<DeviceContact>,
    hasContactsPermission: Boolean,
    ruleConflicts: List<RuleConflictItem> = emptyList(),
    onOpenDrawer: () -> Unit,
    onAddRule: (value: String, type: SenderRuleType) -> Unit,
    onAddCompoundRule: (CompoundRuleSpec) -> Unit = {},
    onUpdateCompoundRule: (Long, CompoundRuleSpec) -> Unit = { _, _ -> },
    onAddSimultaneousRules: (whitelistInput: String, blacklistInput: String, keywordInput: String) -> Unit = { _, _, _ -> },
    onUpdateRule: (ruleId: Long, value: String, type: SenderRuleType) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onToggleRuleEnabled: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteRulesBatch: (List<Long>) -> Unit,
    onReapplyRules: () -> Unit,
    onRestoreDefaultAntiSpamRules: () -> Unit = {},
    onResetOnDeviceLearning: () -> Unit = {},
    onExportRulePack: () -> Unit = {},
    onImportRulePack: () -> Unit = {},
    onAlwaysTrustContactsChange: (Boolean) -> Unit,
    onBlockLinksFromUnknownChange: (Boolean) -> Unit,
    onStrictnessChange: (FilterStrictness) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalUiAppearance.current
    val ext = LocalExtendedColors.current

    var newRuleValue by remember { mutableStateOf("") }
    var newRuleType by remember { mutableStateOf(SenderRuleType.BLACKLIST) }
    var activeFilterTab by remember { mutableStateOf(RuleFilterTab.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showRuleSettings by remember { mutableStateOf(true) }
    var showSimultaneousCard by remember { mutableStateOf(true) }
    var batchWhitelistInput by remember { mutableStateOf("") }
    var batchBlacklistInput by remember { mutableStateOf("") }
    var batchKeywordInput by remember { mutableStateOf("") }

    var showContactPicker by remember { mutableStateOf(false) }
    var contactPickerTarget by remember { mutableStateOf(RuleContactPickerTarget.SINGLE_RULE) }
    var contactSearchQuery by remember { mutableStateOf("") }

    var editingRule by remember { mutableStateOf<SenderRuleEntity?>(null) }
    var editingRuleValue by remember { mutableStateOf("") }
    var editingRuleType by remember { mutableStateOf(SenderRuleType.BLACKLIST) }

    var showCompoundBuilderDialog by remember { mutableStateOf(false) }
    var editingCompoundRuleId by remember { mutableStateOf<Long?>(null) }
    var compoundInitialSpec by remember { mutableStateOf(CompoundRuleSpec()) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedRuleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val whitelistCount = remember(rules) { rules.count { it.ruleType == SenderRuleType.WHITELIST } }
    val blacklistCount = remember(rules) { rules.count { it.ruleType == SenderRuleType.BLACKLIST } }
    val keywordCount = remember(rules) { rules.count { it.ruleType == SenderRuleType.KEYWORD_BLOCK } }
    val ignoredCount = remember(rules) { rules.count { !it.isEnabled } }

    val filteredRules = remember(rules, activeFilterTab, searchQuery) {
        val q = searchQuery.trim()
        rules.filter { rule ->
            val matchesTab = activeFilterTab.ruleType == null || rule.ruleType == activeFilterTab.ruleType
            val matchesSearch = q.isEmpty() ||
                rule.value.contains(q, ignoreCase = true) ||
                rule.normalizedValue.contains(q, ignoreCase = true) ||
                rule.ruleType.titleFa.contains(q, ignoreCase = true)
            matchesTab && matchesSearch
        }
    }

    val isSelectionActive = selectionMode || selectedRuleIds.isNotEmpty()
    val suggestedKeywords = remember {
        listOf("وام فوری", "قرعه‌کشی", "لغو۱۱", "فروش ویژه", "تور کیش", "شارژ هدیه")
    }

    if (showContactPicker) {
        val visibleContacts = remember(contacts, contactSearchQuery) {
            val q = contactSearchQuery.trim()
            if (q.isEmpty()) contacts
            else contacts.filter {
                it.name.contains(q, ignoreCase = true) || it.phoneNumber.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = {
                showContactPicker = false
                contactSearchQuery = ""
            },
            title = { Text("انتخاب مخاطب برای قانون") },
            text = {
                SetDialogImeResize()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!hasContactsPermission) {
                        Text(
                            text = "برای نمایش لیست مخاطبین گوشی، دسترسی مخاطبین را تأیید کنید.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = onRequestPermissions) {
                            Text("اعطای دسترسی مخاطبین")
                        }
                    } else {
                        OutlinedTextField(
                            value = contactSearchQuery,
                            onValueChange = { contactSearchQuery = it },
                            label = { Text("جستجوی نام یا شماره") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (visibleContacts.isEmpty()) {
                            Text(
                                text = "مخاطبی با این مشخصات پیدا نشد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(visibleContacts.take(80), key = { "${it.normalizedNumber}_${it.phoneNumber}" }) { contact ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                when (contactPickerTarget) {
                                                    RuleContactPickerTarget.SINGLE_RULE -> {
                                                        newRuleValue = contact.phoneNumber
                                                    }
                                                    RuleContactPickerTarget.BATCH_WHITELIST -> {
                                                        batchWhitelistInput = if (batchWhitelistInput.isBlank()) {
                                                            contact.phoneNumber
                                                        } else {
                                                            "${batchWhitelistInput.trimEnd('،', ',', ' ')}، ${contact.phoneNumber}"
                                                        }
                                                    }
                                                    RuleContactPickerTarget.BATCH_BLACKLIST -> {
                                                        batchBlacklistInput = if (batchBlacklistInput.isBlank()) {
                                                            contact.phoneNumber
                                                        } else {
                                                            "${batchBlacklistInput.trimEnd('،', ',', ' ')}، ${contact.phoneNumber}"
                                                        }
                                                    }
                                                }
                                                showContactPicker = false
                                                contactSearchQuery = ""
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = contact.displayLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (contact.hasRealName) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = contact.phoneNumber,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showContactPicker = false
                        contactSearchQuery = ""
                    }
                ) {
                    Text("بستن")
                }
            }
        )
    }

    if (showCompoundBuilderDialog) {
        CompoundRuleBuilderDialog(
            isEditing = editingCompoundRuleId != null,
            initialSpec = compoundInitialSpec,
            onDismiss = {
                showCompoundBuilderDialog = false
                editingCompoundRuleId = null
            },
            onSave = { spec ->
                val targetId = editingCompoundRuleId
                showCompoundBuilderDialog = false
                editingCompoundRuleId = null
                if (targetId != null) {
                    onUpdateCompoundRule(targetId, spec)
                } else {
                    onAddCompoundRule(spec)
                }
            }
        )
    }

    editingRule?.let { target ->
        AlertDialog(
            onDismissRequest = { editingRule = null },
            title = { Text("ویرایش قانون شخصی") },
            text = {
                SetDialogImeResize()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SenderRuleType.entries
                            .filter { it != SenderRuleType.REGEX_COMPOUND }
                            .forEach { type ->
                                FilterChip(
                                    selected = editingRuleType == type,
                                    onClick = { editingRuleType = type },
                                    label = { Text(type.shortLabelFa(), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }
                    OutlinedTextField(
                        value = editingRuleValue,
                        onValueChange = { editingRuleValue = it },
                        label = {
                            Text(
                                when (editingRuleType) {
                                    SenderRuleType.KEYWORD_BLOCK -> "کلمه یا عبارت مسدود"
                                    SenderRuleType.PREFIX_BLOCK -> "الگوی پیش‌شماره (مثلاً 3000* یا INTL_UNKNOWN)"
                                    else -> "شماره یا سرشماره"
                                }
                            )
                        },
                        textStyle = TextStyle(
                            textDirection = if (editingRuleType == SenderRuleType.KEYWORD_BLOCK) {
                                TextDirection.Rtl
                            } else {
                                TextDirection.ContentOrLtr
                            }
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_rule_value_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRule(target.id, editingRuleValue, editingRuleType)
                        editingRule = null
                    },
                    enabled = editingRuleValue.isNotBlank(),
                    modifier = Modifier.testTag("save_edited_rule_button")
                ) {
                    Text("ذخیره و اعمال")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingRule = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("حذف دسته‌جمعی قوانین") },
            text = {
                Text("آیا می‌خواهید ${toPersianDigits(selectedRuleIds.size.toString())} قانون انتخاب‌شده حذف و پیامک‌ها دوباره بررسی شوند؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = selectedRuleIds.toList()
                        showBatchDeleteConfirm = false
                        selectionMode = false
                        selectedRuleIds = emptySet()
                        onDeleteRulesBatch(ids)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_batch_delete_rules_button")
                ) {
                    Text("حذف قوانین")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("personal_rules_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("personal_rules_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "قوانین شخصی",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مدیریت لیست سیاه، لیست سفید، کلمات مسدود و تنظیمات فیلتر",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onReapplyRules,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reapply_rules_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = stringResource(R.string.cd_reapply_rules),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
        ) {

        // 3 Interactive Summary Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RuleSummaryStatCard(
                    title = "لیست سفید",
                    count = whitelistCount,
                    icon = Icons.Filled.VerifiedUser,
                    accentColor = MaterialTheme.colorScheme.primary,
                    selected = activeFilterTab == RuleFilterTab.WHITELIST,
                    onClick = {
                        activeFilterTab = if (activeFilterTab == RuleFilterTab.WHITELIST) RuleFilterTab.ALL else RuleFilterTab.WHITELIST
                    },
                    modifier = Modifier.weight(1f)
                )
                RuleSummaryStatCard(
                    title = "لیست سیاه",
                    count = blacklistCount,
                    icon = Icons.Filled.Block,
                    accentColor = MaterialTheme.colorScheme.error,
                    selected = activeFilterTab == RuleFilterTab.BLACKLIST,
                    onClick = {
                        activeFilterTab = if (activeFilterTab == RuleFilterTab.BLACKLIST) RuleFilterTab.ALL else RuleFilterTab.BLACKLIST
                    },
                    modifier = Modifier.weight(1f)
                )
                RuleSummaryStatCard(
                    title = "کلمات مسدود",
                    count = keywordCount,
                    icon = Icons.Filled.TextFields,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    selected = activeFilterTab == RuleFilterTab.KEYWORD_BLOCK,
                    onClick = {
                        activeFilterTab = if (activeFilterTab == RuleFilterTab.KEYWORD_BLOCK) RuleFilterTab.ALL else RuleFilterTab.KEYWORD_BLOCK
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Add Rule Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "افزودن قانون جدید",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SenderRuleType.entries.forEach { type ->
                            FilterChip(
                                selected = newRuleType == type,
                                onClick = { newRuleType = type },
                                label = { Text(type.titleFa, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rule_type_chip_${type.name}")
                            )
                        }
                    }

                    if (newRuleType == SenderRuleType.REGEX_COMPOUND) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "برای ترکیب شروط فرستنده (شروع/Regex)، کلمات الزامی، کلمات استثنا (مثلاً «وام» شامل نباشد) و Regex متن از سازنده بصری استفاده کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Button(
                                    onClick = {
                                        editingCompoundRuleId = null
                                        compoundInitialSpec = CompoundRuleSpec()
                                        showCompoundBuilderDialog = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_compound_rule_builder_button")
                                ) {
                                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ساخت قانون ترکیبی / Regex")
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newRuleValue,
                                onValueChange = { newRuleValue = it },
                                label = {
                                    Text(
                                        when (newRuleType) {
                                            SenderRuleType.KEYWORD_BLOCK -> "کلمه کلیدی (مثلاً: تور کیش)"
                                            SenderRuleType.PREFIX_BLOCK -> "پیش‌شماره/کشور (مثلاً: 3000* یا +971* یا INTL_UNKNOWN)"
                                            else -> "شماره یا سرشماره (مثلاً: +983000...)"
                                        }
                                    )
                                },
                                textStyle = TextStyle(
                                    textDirection = if (newRuleType == SenderRuleType.KEYWORD_BLOCK) {
                                        TextDirection.Rtl
                                    } else {
                                        TextDirection.ContentOrLtr
                                    }
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                trailingIcon = if (newRuleType == SenderRuleType.WHITELIST || newRuleType == SenderRuleType.BLACKLIST) {
                                    {
                                        IconButton(
                                            onClick = {
                                                contactPickerTarget = RuleContactPickerTarget.SINGLE_RULE
                                                showContactPicker = true
                                            },
                                            modifier = Modifier.testTag("pick_contact_for_rule_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Contacts,
                                                contentDescription = stringResource(R.string.cd_pick_contact),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("new_rule_input")
                            )

                            Button(
                                onClick = {
                                    if (newRuleValue.isNotBlank()) {
                                        onAddRule(newRuleValue, newRuleType)
                                        newRuleValue = ""
                                    }
                                },
                                enabled = newRuleValue.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("add_rule_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "افزودن قانون")
                            }
                        }
                    }

                    AnimatedVisibility(visible = newRuleType == SenderRuleType.PREFIX_BLOCK) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "الگوهای آماده پیش‌شماره و بین‌الملل:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val presets = listOf(
                                    "INTL_UNKNOWN" to "شماره‌های بین‌المللی (غیر +98)",
                                    "+971*" to "امارات (+971*)",
                                    "3000*" to "پیش‌شماره 3000*",
                                    "0912888*" to "رنج 0912888*"
                                )
                                presets.forEach { (value, label) ->
                                    AssistChip(
                                        onClick = { newRuleValue = value },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = newRuleType == SenderRuleType.KEYWORD_BLOCK) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "پیشنهاد کلمات پرتکرار تبلیغاتی:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                suggestedKeywords.forEach { kw ->
                                    AssistChip(
                                        onClick = { newRuleValue = kw },
                                        label = { Text(kw, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Simultaneous 3-Rule Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSimultaneousCard = !showSimultaneousCard }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "ثبت همزمان هر سه قانون (سفید، سیاه و کلمات)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "هر سه مورد با هم به‌صورت موازی روی کل پیامک‌ها اعمال می‌شوند",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showSimultaneousCard) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = showSimultaneousCard) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = batchWhitelistInput,
                                onValueChange = { batchWhitelistInput = it },
                                label = { Text("۱) شماره‌های لیست سفید (با ویرگول یا خط جدید جدا کنید)") },
                                placeholder = { Text("مثلاً: 09120000000، BankMellat") },
                                textStyle = TextStyle(textDirection = TextDirection.ContentOrLtr),
                                minLines = 1,
                                maxLines = 3,
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            contactPickerTarget = RuleContactPickerTarget.BATCH_WHITELIST
                                            showContactPicker = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Contacts,
                                            contentDescription = "انتخاب مخاطب برای لیست سفید",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("simultaneous_whitelist_input")
                            )

                            OutlinedTextField(
                                value = batchBlacklistInput,
                                onValueChange = { batchBlacklistInput = it },
                                label = { Text("۲) شماره‌های لیست سیاه (با ویرگول یا خط جدید جدا کنید)") },
                                placeholder = { Text("مثلاً: 30005555، +981000222") },
                                textStyle = TextStyle(textDirection = TextDirection.ContentOrLtr),
                                minLines = 1,
                                maxLines = 3,
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            contactPickerTarget = RuleContactPickerTarget.BATCH_BLACKLIST
                                            showContactPicker = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Contacts,
                                            contentDescription = "انتخاب مخاطب برای لیست سیاه",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("simultaneous_blacklist_input")
                            )

                            OutlinedTextField(
                                value = batchKeywordInput,
                                onValueChange = { batchKeywordInput = it },
                                label = { Text("۳) کلمات کلیدی مسدود (با ویرگول یا خط جدید جدا کنید)") },
                                placeholder = { Text("مثلاً: وام فوری، قرعه‌کشی، تخفیف ویژه") },
                                textStyle = TextStyle(textDirection = TextDirection.Rtl),
                                minLines = 1,
                                maxLines = 3,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("simultaneous_keywords_input")
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                suggestedKeywords.forEach { kw ->
                                    AssistChip(
                                        onClick = {
                                            batchKeywordInput = if (batchKeywordInput.isBlank()) {
                                                kw
                                            } else {
                                                "${batchKeywordInput.trimEnd('،', ',', ' ')}، $kw"
                                            }
                                        },
                                        label = { Text("+ $kw", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    onAddSimultaneousRules(
                                        batchWhitelistInput,
                                        batchBlacklistInput,
                                        batchKeywordInput
                                    )
                                    batchWhitelistInput = ""
                                    batchBlacklistInput = ""
                                    batchKeywordInput = ""
                                },
                                enabled = batchWhitelistInput.isNotBlank() ||
                                    batchBlacklistInput.isNotBlank() ||
                                    batchKeywordInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("submit_simultaneous_rules_button")
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ثبت و اجرای همزمان هر سه قانون")
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Rule Settings & Priority Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRuleSettings = !showRuleSettings }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تنظیمات و اولویت اجرای قوانین",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (showRuleSettings) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = showRuleSettings) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Spacer(modifier = Modifier.height(6.dp))

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ترتیب اولویت: ۱) لیست سفید  ←  ۲) لیست سیاه  ←  ۳) کلمات مسدود  ←  ۴) موتور هوشمند سپر پیامک",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            RuleSettingSwitchRow(
                                title = "اعتماد همیشگی به مخاطبین ذخیره شده",
                                subtitle = "پیامک‌های مخاطبین گوشی بدون انتقال به تبلیغات نمایش داده می‌شوند (مگر با لیست سیاه).",
                                checked = settings.alwaysTrustContacts,
                                onCheckedChange = onAlwaysTrustContactsChange
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            RuleSettingSwitchRow(
                                title = "مسدودسازی لینک‌های مشکوک ناشناس",
                                subtitle = "پیامک‌های دارای لینک از شماره‌های ناشناس غیربانکی فوراً قرنطینه شوند.",
                                checked = settings.blockLinksFromUnknown,
                                onCheckedChange = onBlockLinksFromUnknownChange
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "سخت‌گیری موتور هوشمند (پس از قوانین شخصی)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterStrictness.entries.forEach { level ->
                                        FilterChip(
                                            selected = settings.strictness == level,
                                            onClick = { onStrictnessChange(level) },
                                            label = { Text(level.titleFa, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                Text(
                                    text = settings.strictness.descriptionFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            OutlinedButton(
                                onClick = onReapplyRules,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("reapply_rules_card_button")
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("اعمال مجدد تمام قوانین روی پیامک‌های موجود")
                            }

                            OutlinedButton(
                                onClick = onRestoreDefaultAntiSpamRules,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("restore_default_rules_button")
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("بازگردانی قوانین پیش‌فرض ضدتبلیغ")
                            }
                        }
                    }
                }
            }
        }

        // #49 Rule Conflict Detector Card
        if (ruleConflicts.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_conflicts_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "هشدار تشخیص تداخل قوانین (${toPersianDigits(ruleConflicts.size.toString())} مورد)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        ruleConflicts.take(6).forEach { conflict ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (conflict.severity == RuleConflictSeverity.HIGH) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = conflict.titleFa,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = conflict.descriptionFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    conflict.disableOrDeleteRuleId?.let { targetRuleId ->
                                        OutlinedButton(
                                            onClick = { onDeleteRule(targetRuleId) },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("resolve_conflict_btn_${conflict.id}")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(conflict.suggestedActionLabelFa, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // #5 On-Device Learning + #6 Rule Pack Share Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "یادگیری هوشمند روی دستگاه و اشتراک بسته قوانین",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "با جابه‌جایی دستی پیامک‌ها بین تبلیغات و صندوق، مدل محلی به صورت خودکار اصلاحات شما را یاد می‌گیرد (${toPersianDigits(settings.learnedSenderScores.size.toString())} فرستنده و ${toPersianDigits(settings.learnedTokenScores.size.toString())} کلیدواژه).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.learnedSenderScores.isNotEmpty() || settings.learnedTokenScores.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onResetOnDeviceLearning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("reset_learning_memory_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("بازنشانی حافظه یادگیری محلی")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportRulePack,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_rule_pack_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("خروجی بسته قوانین", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onImportRulePack,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("import_rule_pack_button")
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("وارد کردن بسته", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Filter tabs + search + selection toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append("فهرست قوانین (${toPersianDigits(filteredRules.size.toString())})")
                            if (ignoredCount > 0) {
                                append(" • ${toPersianDigits(ignoredCount.toString())} نادیده‌گرفته‌شده")
                            }
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (filteredRules.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                if (isSelectionActive) {
                                    selectionMode = false
                                    selectedRuleIds = emptySet()
                                } else {
                                    selectionMode = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("rules_toggle_selection_mode")
                        ) {
                            Icon(
                                imageVector = if (isSelectionActive) Icons.Filled.Close else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSelectionActive) "انصراف" else "حذف چندتایی")
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RuleFilterTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeFilterTab == tab,
                            onClick = { activeFilterTab = tab },
                            label = { Text(tab.titleFa, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("rules_filter_tab_${tab.name}")
                        )
                    }
                }

                if (rules.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو در شماره‌ها یا کلمات کلیدی...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rules_search_input")
                    )
                }
            }
        }

        // Batch Delete Toolbar
        item {
            AnimatedVisibility(visible = isSelectionActive && filteredRules.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${toPersianDigits(selectedRuleIds.size.toString())} قانون انتخاب شده",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val allVisibleIds = filteredRules.map { it.id }.toSet()
                                    selectedRuleIds = if (selectedRuleIds.containsAll(allVisibleIds)) {
                                        emptySet()
                                    } else {
                                        allVisibleIds
                                    }
                                },
                                modifier = Modifier.testTag("rules_select_all_button")
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("انتخاب همه")
                            }
                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = selectedRuleIds.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("rules_batch_delete_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("حذف گروهی")
                            }
                        }
                    }
                }
            }
        }

        if (filteredRules.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = if (rules.isEmpty()) "هنوز قانونی ثبت نشده است" else "قانونی با این فیلتر پیدا نشد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "شما می‌توانید شماره‌های مزاحم را در لیست سیاه، فرستنده‌های مطمئن را در لیست سفید و کلمات تبلیغاتی را برای مسدودسازی خودکار ثبت کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredRules, key = { it.id }) { rule ->
                val isSelected = selectedRuleIds.contains(rule.id)
                val isIgnored = !rule.isEnabled
                val (badgeIcon, badgeTint, badgeContainer) = when (rule.ruleType) {
                    SenderRuleType.WHITELIST -> Triple(
                        Icons.Filled.VerifiedUser,
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                    SenderRuleType.BLACKLIST -> Triple(
                        Icons.Filled.Block,
                        MaterialTheme.colorScheme.error,
                        MaterialTheme.colorScheme.errorContainer
                    )
                    SenderRuleType.KEYWORD_BLOCK -> Triple(
                        Icons.Filled.TextFields,
                        MaterialTheme.colorScheme.tertiary,
                        MaterialTheme.colorScheme.tertiaryContainer
                    )
                    SenderRuleType.PREFIX_BLOCK -> Triple(
                        Icons.Filled.Language,
                        MaterialTheme.colorScheme.error,
                        MaterialTheme.colorScheme.errorContainer
                    )
                    SenderRuleType.REGEX_COMPOUND -> Triple(
                        Icons.Filled.AutoFixHigh,
                        MaterialTheme.colorScheme.secondary,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isSelected -> ext.selectedCardBg
                            isIgnored -> MaterialTheme.colorScheme.surfaceContainerLow
                            else -> MaterialTheme.colorScheme.surfaceContainerLowest
                        }
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 1.4.dp else 0.8.dp,
                        color = when {
                            isSelected -> ext.selectedCardBorder
                            isIgnored -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (isSelectionActive) {
                                    selectedRuleIds = if (isSelected) selectedRuleIds - rule.id else selectedRuleIds + rule.id
                                } else if (rule.ruleType == SenderRuleType.REGEX_COMPOUND) {
                                    editingCompoundRuleId = rule.id
                                    compoundInitialSpec = AdvancedRuleEngine.decodeCompoundRule(rule.value) ?: CompoundRuleSpec()
                                    showCompoundBuilderDialog = true
                                } else {
                                    editingRule = rule
                                    editingRuleValue = rule.value
                                    editingRuleType = rule.ruleType
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedRuleIds = selectedRuleIds + rule.id
                            }
                        )
                        .testTag("personal_rule_card_${rule.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSelectionActive) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = {
                                    selectedRuleIds = if (isSelected) selectedRuleIds - rule.id else selectedRuleIds + rule.id
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (isIgnored) badgeContainer.copy(alpha = 0.45f) else badgeContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = badgeIcon,
                                    contentDescription = null,
                                    tint = if (isIgnored) badgeTint.copy(alpha = 0.5f) else badgeTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            val displayValue = when (rule.ruleType) {
                                SenderRuleType.KEYWORD_BLOCK -> rule.value
                                SenderRuleType.PREFIX_BLOCK -> AdvancedRuleEngine.formatPrefixRuleLabelFa(rule.value)
                                SenderRuleType.REGEX_COMPOUND -> AdvancedRuleEngine.formatCompoundRuleSummaryFa(rule.value)
                                else -> IranianEntityMetadata.formatSenderForRtl(rule.value)
                            }
                            Text(
                                text = displayValue,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isIgnored) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(rule.ruleType.shortLabelFa())
                                    append(" • ")
                                    append(toPersianDigits(IranianEntityMetadata.formatJalaliDateTimeFa(rule.createdAt)))
                                    if (isIgnored) {
                                        append(" • نادیده‌گرفته‌شده")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { onToggleRuleEnabled(rule.id, !rule.isEnabled) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_ignore_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = if (rule.isEnabled) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(
                                    if (rule.isEnabled) R.string.cd_ignore_rule else R.string.cd_enable_rule
                                ),
                                tint = if (rule.isEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                            )
                        }

                        IconButton(
                            onClick = {
                                if (rule.ruleType == SenderRuleType.REGEX_COMPOUND) {
                                    editingCompoundRuleId = rule.id
                                    compoundInitialSpec = AdvancedRuleEngine.decodeCompoundRule(rule.value) ?: CompoundRuleSpec()
                                    showCompoundBuilderDialog = true
                                } else {
                                    editingRule = rule
                                    editingRuleValue = rule.value
                                    editingRuleType = rule.ruleType
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.cd_edit_rule),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        IconButton(
                            onClick = { onDeleteRule(rule.id) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_rule),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun RuleSummaryStatCard(
    title: String,
    count: Int,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 0.8.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = toPersianDigits(count.toString()),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RuleSettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun SenderRuleType.shortLabelFa(): String = when (this) {
    SenderRuleType.WHITELIST -> "لیست سفید"
    SenderRuleType.BLACKLIST -> "لیست سیاه"
    SenderRuleType.KEYWORD_BLOCK -> "کلمه کلیدی مسدود"
    SenderRuleType.PREFIX_BLOCK -> "پیش‌شماره/کشور"
    SenderRuleType.REGEX_COMPOUND -> "ترکیبی / Regex"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompoundRuleBuilderDialog(
    isEditing: Boolean,
    initialSpec: CompoundRuleSpec,
    onDismiss: () -> Unit,
    onSave: (CompoundRuleSpec) -> Unit
) {
    var senderMode by remember(initialSpec) { mutableStateOf(initialSpec.senderMode) }
    var senderPattern by remember(initialSpec) { mutableStateOf(initialSpec.senderPattern) }
    var bodyInclude by remember(initialSpec) { mutableStateOf(initialSpec.bodyInclude) }
    var bodyExclude by remember(initialSpec) { mutableStateOf(initialSpec.bodyExclude) }
    var bodyRegex by remember(initialSpec) { mutableStateOf(initialSpec.bodyRegex) }
    var actionBlock by remember(initialSpec) { mutableStateOf(initialSpec.actionBlock) }

    val senderRegexError = remember(senderMode, senderPattern) {
        if (senderMode == CompoundSenderMode.REGEX && senderPattern.isNotBlank()) {
            AdvancedRuleEngine.validateRegexPattern(senderPattern).exceptionOrNull()?.message
        } else null
    }
    val bodyRegexError = remember(bodyRegex) {
        if (bodyRegex.isNotBlank()) {
            AdvancedRuleEngine.validateRegexPattern(bodyRegex).exceptionOrNull()?.message
        } else null
    }

    val currentSpec = CompoundRuleSpec(
        senderMode = senderMode,
        senderPattern = senderPattern.trim(),
        bodyInclude = bodyInclude.trim(),
        bodyExclude = bodyExclude.trim(),
        bodyRegex = bodyRegex.trim(),
        actionBlock = actionBlock
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "ویرایش قانون ترکیبی / Regex" else "ساخت قانون ترکیبی / Regex",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            SetDialogImeResize()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedButton(
                        onClick = {
                            senderMode = CompoundSenderMode.STARTS_WITH
                            senderPattern = "3000"
                            bodyInclude = ""
                            bodyExclude = "وام"
                            bodyRegex = ""
                            actionBlock = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("الگوی نمونه: شروع با ۳۰۰۰ و بدون «وام»")
                    }
                }
                item {
                    Text(
                        text = "شرط فرستنده:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CompoundSenderMode.entries.forEach { mode ->
                            FilterChip(
                                selected = senderMode == mode,
                                onClick = { senderMode = mode },
                                label = { Text(mode.titleFa, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (senderMode != CompoundSenderMode.ANY) {
                    item {
                        OutlinedTextField(
                            value = senderPattern,
                            onValueChange = { senderPattern = it },
                            label = { Text("الگوی فرستنده (مثلاً 3000 یا ^(1000|3000))") },
                            isError = senderRegexError != null,
                            supportingText = senderRegexError?.let { { Text(it) } },
                            singleLine = true,
                            textStyle = TextStyle(textDirection = TextDirection.ContentOrLtr),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compound_sender_pattern_input")
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = bodyInclude,
                        onValueChange = { bodyInclude = it },
                        label = { Text("متن شامل این عبارت باشد (اختیاری)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compound_body_include_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = bodyExclude,
                        onValueChange = { bodyExclude = it },
                        label = { Text("متن شامل این عبارت نباشد / استثنا (اختیاری)") },
                        placeholder = { Text("مثلاً: وام") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compound_body_exclude_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = bodyRegex,
                        onValueChange = { bodyRegex = it },
                        label = { Text("الگوی Regex روی متن (اختیاری)") },
                        placeholder = { Text("مثلاً: کد\\s*تخفیف|\\d{2}٪") },
                        isError = bodyRegexError != null,
                        supportingText = bodyRegexError?.let { { Text(it) } },
                        singleLine = true,
                        textStyle = TextStyle(textDirection = TextDirection.ContentOrLtr),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compound_body_regex_input")
                    )
                }
                item {
                    Text(
                        text = "اقدام نهایی در صورت تطبیق:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = actionBlock,
                            onClick = { actionBlock = true },
                            label = { Text("مسدود شود") }
                        )
                        FilterChip(
                            selected = !actionBlock,
                            onClick = { actionBlock = false },
                            label = { Text("مجاز (لیست سفید)") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(currentSpec) },
                enabled = currentSpec.isMeaningful && senderRegexError == null && bodyRegexError == null,
                modifier = Modifier.testTag("compound_rule_save_button")
            ) {
                Text("ثبت قانون ترکیبی")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

