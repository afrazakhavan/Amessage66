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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.QuickReplyItem
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.PersianTextNormalizer
import com.example.security.SecurityLockHelper
import com.example.sms.ContactsResolver
import com.example.sms.DeviceContact
import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import com.example.ui.components.AskSimSlotDialog
import com.example.ui.components.ScheduleSmsDialog
import com.example.ui.components.toPersianDigits

private data class SelectedRecipient(
    val phoneNumber: String,
    val displayName: String
) {
    val hasRealName: Boolean
        get() = ContactsResolver.hasRealContactName(displayName, phoneNumber)

    val displayLabel: String
        get() = if (hasRealName) displayName.trim() else phoneNumber
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ComposeSmsSheet(
    initialRecipient: String = "",
    initialBody: String = "",
    contacts: List<DeviceContact>,
    hasContactsPermission: Boolean,
    hasSendPermission: Boolean,
    confirmBeforeSend: Boolean,
    availableSims: List<SimSlotInfo> = emptyList(),
    preferredSimSlot: Int = 0,
    isSending: Boolean,
    quickReplyItems: List<QuickReplyItem> = UserPreferencesRepository.DEFAULT_QUICK_REPLY_ITEMS,
    onOpenQuickRepliesManager: () -> Unit = {},
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSendSms: (destination: String, body: String, simSlotOverride: Int?) -> Unit,
    onSendGroupSms: (recipients: List<String>, groupName: String, body: String, simSlotOverride: Int?) -> Unit,
    onScheduleSms: (destination: String, body: String, simSlotOverride: Int?, scheduledAtMillis: Long) -> Unit = { _, _, _, _ -> },
    onScheduleGroupSms: (recipients: List<String>, groupName: String, body: String, simSlotOverride: Int?, scheduledAtMillis: Long) -> Unit = { _, _, _, _, _ -> }
) {
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var recipientInput by remember(initialRecipient) { mutableStateOf(initialRecipient) }
    var groupNameInput by remember { mutableStateOf("") }
    var messageBody by remember(initialBody) { mutableStateOf(initialBody) }

    val selectedRecipients = remember { mutableStateListOf<SelectedRecipient>() }
    var showContactPicker by remember { mutableStateOf(false) }
    var showQuickRepliesSheet by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showAskSimDialog by remember { mutableStateOf(false) }
    var askSimForSchedule by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var pendingConfirmedSimSlot by remember { mutableStateOf<Int?>(null) }
    var pendingScheduleSimSlot by remember { mutableStateOf<Int?>(null) }

    fun resolveRecipientLabel(rawPhone: String): String {
        val clean = SecurityLockHelper.sanitizeSmsRecipient(rawPhone)
        val normClean = PersianTextNormalizer.normalizeSender(clean)
        val selectedMatch = selectedRecipients.firstOrNull { rec ->
            rec.phoneNumber == clean ||
                PersianTextNormalizer.normalizeSender(rec.phoneNumber) == normClean
        }
        if (selectedMatch != null && selectedMatch.hasRealName) {
            return selectedMatch.displayLabel
        }
        val matchedContact = ContactsResolver.findMatchingContact(contacts, clean.ifBlank { rawPhone })
        if (matchedContact != null && matchedContact.hasRealName) {
            return matchedContact.name.trim()
        }
        return clean.ifBlank { rawPhone }
    }

    LaunchedEffect(initialRecipient, contacts) {
        val cleanInitial = SecurityLockHelper.sanitizeSmsRecipient(initialRecipient)
        if (cleanInitial.isNotBlank() && selectedRecipients.isEmpty() && recipientInput == initialRecipient) {
            val matched = ContactsResolver.findMatchingContact(contacts, cleanInitial)
            if (matched != null && matched.hasRealName) {
                selectedRecipients.add(
                    SelectedRecipient(
                        phoneNumber = cleanInitial,
                        displayName = matched.name.trim()
                    )
                )
                recipientInput = ""
            }
        }
    }

    fun appendQuickReplyLines(lines: List<String>) {
        val cleanLines = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanLines.isEmpty()) return
        val combined = cleanLines.joinToString("\n")
        messageBody = if (messageBody.isBlank()) combined else "${messageBody.trimEnd()}\n$combined"
    }

    fun addManualRecipient() {
        val clean = SecurityLockHelper.sanitizeSmsRecipient(recipientInput)
        if (clean.isBlank()) return
        val normClean = PersianTextNormalizer.normalizeSender(clean)
        if (selectedRecipients.none {
                it.phoneNumber == clean || PersianTextNormalizer.normalizeSender(it.phoneNumber) == normClean
            }
        ) {
            val matched = ContactsResolver.findMatchingContact(contacts, clean)
            val resolvedName = matched?.takeIf { it.hasRealName }?.name?.trim().orEmpty()
            selectedRecipients.add(SelectedRecipient(phoneNumber = clean, displayName = resolvedName))
        }
        recipientInput = ""
    }

    val effectiveRecipients: List<String> = buildList {
        selectedRecipients.forEach { add(it.phoneNumber) }
        val extra = SecurityLockHelper.sanitizeSmsRecipient(recipientInput)
        if (extra.isNotBlank() && extra !in this) {
            add(extra)
        }
    }

    val isGroupMode = effectiveRecipients.size > 1

    fun executeSend(simSlotOverride: Int? = null) {
        if (isGroupMode) {
            val resolvedGroupName = groupNameInput.trim().ifBlank {
                "گروه پیامکی (${toPersianDigits(effectiveRecipients.size.toString())} نفر)"
            }
            onSendGroupSms(effectiveRecipients, resolvedGroupName, messageBody, simSlotOverride)
        } else if (effectiveRecipients.size == 1) {
            onSendSms(effectiveRecipients.first(), messageBody, simSlotOverride)
        }
    }

    fun executeSchedule(simSlotOverride: Int? = null, scheduledAtMillis: Long) {
        if (isGroupMode) {
            val resolvedGroupName = groupNameInput.trim().ifBlank {
                "گروه پیامکی (${toPersianDigits(effectiveRecipients.size.toString())} نفر)"
            }
            onScheduleGroupSms(effectiveRecipients, resolvedGroupName, messageBody, simSlotOverride, scheduledAtMillis)
        } else if (effectiveRecipients.size == 1) {
            onScheduleSms(effectiveRecipients.first(), messageBody, simSlotOverride, scheduledAtMillis)
        }
    }

    fun triggerScheduleFlow() {
        if (!hasSendPermission) {
            onRequestPermissions()
        } else if (effectiveRecipients.isNotEmpty() && messageBody.isNotBlank() && !isSending) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (preferredSimSlot == SimCardHelper.SIM_SLOT_ASK_EVERY_TIME) {
                askSimForSchedule = true
                showAskSimDialog = true
            } else {
                pendingScheduleSimSlot = null
                showScheduleDialog = true
            }
        }
    }

    if (showAskSimDialog) {
        AskSimSlotDialog(
            availableSims = availableSims,
            onSelectSlot = { chosenSlot ->
                showAskSimDialog = false
                if (askSimForSchedule) {
                    askSimForSchedule = false
                    pendingScheduleSimSlot = chosenSlot
                    showScheduleDialog = true
                } else if (confirmBeforeSend) {
                    pendingConfirmedSimSlot = chosenSlot
                    showConfirmDialog = true
                } else {
                    executeSend(chosenSlot)
                }
            },
            onDismiss = {
                showAskSimDialog = false
                askSimForSchedule = false
            }
        )
    }

    if (showScheduleDialog) {
        val slotToSchedule = pendingScheduleSimSlot ?: preferredSimSlot
        val simLabel = SimCardHelper.carrierOrSlotLabel(availableSims, slotToSchedule)
        val recipientSummary = if (isGroupMode) {
            groupNameInput.trim().ifBlank { "گروه (${toPersianDigits(effectiveRecipients.size.toString())} نفر)" }
        } else {
            val singlePhone = effectiveRecipients.firstOrNull().orEmpty()
            IranianEntityMetadata.formatSenderForRtl(resolveRecipientLabel(singlePhone))
        }
        ScheduleSmsDialog(
            recipientSummary = recipientSummary,
            messagePreview = messageBody,
            simLabel = simLabel,
            onConfirmSchedule = { scheduledAtMillis ->
                val chosen = pendingScheduleSimSlot
                showScheduleDialog = false
                pendingScheduleSimSlot = null
                executeSchedule(chosen, scheduledAtMillis)
            },
            onDismiss = {
                showScheduleDialog = false
                pendingScheduleSimSlot = null
            }
        )
    }

    if (showConfirmDialog) {
        val slotToSend = pendingConfirmedSimSlot ?: preferredSimSlot
        val simLabel = SimCardHelper.carrierOrSlotLabel(availableSims, slotToSend)
        AlertDialog(
            onDismissRequest = {
                showConfirmDialog = false
                pendingConfirmedSimSlot = null
            },
            title = { Text(if (isGroupMode) "تأیید ارسال پیامک گروهی" else "تأیید ارسال پیامک") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isGroupMode) {
                            val gName = groupNameInput.trim().ifBlank { "گروه پیامکی (${toPersianDigits(effectiveRecipients.size.toString())} نفر)" }
                            "گروه «$gName» • ${toPersianDigits(effectiveRecipients.size.toString())} گیرنده • $simLabel"
                        } else {
                            val singlePhone = effectiveRecipients.firstOrNull().orEmpty()
                            "گیرنده: ${IranianEntityMetadata.formatSenderForRtl(resolveRecipientLabel(singlePhone))} • $simLabel"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = messageBody,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        val chosen = pendingConfirmedSimSlot
                        pendingConfirmedSimSlot = null
                        executeSend(chosen)
                    }
                ) { Text("ارسال شود") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        pendingConfirmedSimSlot = null
                    }
                ) { Text("بازبینی") }
            }
        )
    }

    if (showContactPicker) {
        ContactPickerDialog(
            contacts = contacts,
            hasContactsPermission = hasContactsPermission,
            initiallySelectedPhones = selectedRecipients.map { it.phoneNumber }.toSet(),
            onDismiss = { showContactPicker = false },
            onRequestPermissions = onRequestPermissions,
            onConfirmSelection = { chosen ->
                selectedRecipients.clear()
                chosen.forEach { contact ->
                    val clean = SecurityLockHelper.sanitizeSmsRecipient(contact.phoneNumber)
                    if (clean.isNotBlank() && selectedRecipients.none { it.phoneNumber == clean }) {
                        selectedRecipients.add(
                            SelectedRecipient(
                                phoneNumber = clean,
                                displayName = contact.takeIf { it.hasRealName }?.name?.trim().orEmpty()
                            )
                        )
                    }
                }
                showContactPicker = false
            }
        )
    }

    if (showQuickRepliesSheet) {
        QuickRepliesPickerSheet(
            quickReplies = quickReplyItems,
            onDismiss = { showQuickRepliesSheet = false },
            onInsertLines = { lines ->
                appendQuickReplyLines(lines)
                showQuickRepliesSheet = false
            },
            onOpenManager = {
                showQuickRepliesSheet = false
                onDismiss()
                onOpenQuickRepliesManager()
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isGroupMode) "ارسال پیامک گروهی" else "ارسال پیامک جدید",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (effectiveRecipients.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${toPersianDigits(effectiveRecipients.size.toString())} گیرنده",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val matchedTypedContact = remember(recipientInput, contacts) {
                val cleanTyped = SecurityLockHelper.sanitizeSmsRecipient(recipientInput)
                if (cleanTyped.length < 4) null
                else ContactsResolver.findMatchingContact(contacts, cleanTyped)?.takeIf { it.hasRealName }
            }
            // Clean recipient field with Contacts Picker IconButton (NO bulky inline contact list!)
            OutlinedTextField(
                value = recipientInput,
                onValueChange = { recipientInput = it },
                label = { Text("شماره گیرنده") },
                placeholder = { Text("مثلاً 09123456789 یا انتخاب از مخاطبین") },
                supportingText = if (matchedTypedContact != null) {
                    { Text("مخاطب: ${matchedTypedContact.name}") }
                } else null,
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (recipientInput.isNotBlank()) {
                            IconButton(
                                onClick = { addManualRecipient() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "افزودن شماره به لیست گیرندگان",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = { showContactPicker = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compose_open_contacts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Contacts,
                                contentDescription = "انتخاب مخاطبین",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrLtr),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_recipient_input")
            )

            if (selectedRecipients.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    selectedRecipients.forEach { rec ->
                        InputChip(
                            selected = true,
                            onClick = { selectedRecipients.remove(rec) },
                            label = {
                                Text(
                                    text = IranianEntityMetadata.formatSenderForRtl(rec.displayLabel),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "حذف گیرنده",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("compose_recipient_chip_${rec.phoneNumber}")
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isGroupMode) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it },
                        label = { Text("نام گروه (اختیاری)") },
                        placeholder = { Text("پیش‌فرض: گروه پیامکی (${toPersianDigits(effectiveRecipients.size.toString())} نفر)") },
                        leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_group_name_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val previewReplies = remember(quickReplyItems) { quickReplyItems.take(3) }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                if (quickReplyItems.isNotEmpty()) {
                    item(key = "compose_quick_replies_more_btn") {
                        AssistChip(
                            onClick = { showQuickRepliesSheet = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                    contentDescription = stringResource(R.string.cd_quick_replies_more),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (quickReplyItems.size > 3) {
                                        "بیشتر (${toPersianDigits(quickReplyItems.size.toString())})"
                                    } else {
                                        "بیشتر"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("compose_quick_replies_more_button")
                        )
                    }
                    items(previewReplies, key = { it.id }) { quick ->
                        SuggestionChip(
                            onClick = { appendQuickReplyLines(listOf(quick.text)) },
                            label = {
                                Text(
                                    text = quick.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                } else {
                    item(key = "compose_quick_replies_manage_btn") {
                        AssistChip(
                            onClick = {
                                onDismiss()
                                onOpenQuickRepliesManager()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "افزودن پاسخ سریع",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = messageBody,
                onValueChange = { messageBody = it },
                label = { Text("متن پیامک") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_body_input")
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = computeSmsCounterLabel(messageBody),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            val canSubmit = effectiveRecipients.isNotEmpty() && messageBody.isNotBlank() && !isSending
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (canSubmit || !hasSendPermission) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    modifier = Modifier
                        .weight(1.45f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .combinedClickable(
                            enabled = canSubmit || !hasSendPermission,
                            onClick = {
                                if (!hasSendPermission) {
                                    onRequestPermissions()
                                } else if (preferredSimSlot == SimCardHelper.SIM_SLOT_ASK_EVERY_TIME) {
                                    askSimForSchedule = false
                                    showAskSimDialog = true
                                } else if (confirmBeforeSend) {
                                    pendingConfirmedSimSlot = null
                                    showConfirmDialog = true
                                } else {
                                    executeSend(null)
                                }
                            },
                            onLongClick = { triggerScheduleFlow() }
                        )
                        .testTag("compose_send_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val contentTint = if (canSubmit || !hasSendPermission) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = contentTint
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "در حال ارسال...",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = contentTint
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                tint = contentTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !hasSendPermission -> "اعطای مجوز ارسال پیامک"
                                    isGroupMode -> "ارسال گروهی (${toPersianDigits(effectiveRecipients.size.toString())} نفر)"
                                    else -> "ارسال پیامک"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = contentTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { triggerScheduleFlow() },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("compose_schedule_button")
                ) {
                    Icon(Icons.Filled.ScheduleSend, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("زمان‌دار", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "نکته: لمس طولانی دکمه ارسال نیز صفحه ارسال در زمان آینده را باز می‌کند.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactPickerDialog(
    contacts: List<DeviceContact>,
    hasContactsPermission: Boolean,
    initiallySelectedPhones: Set<String>,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onConfirmSelection: (List<DeviceContact>) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val checkedPhones = remember(initiallySelectedPhones) {
        mutableStateListOf<String>().apply { addAll(initiallySelectedPhones) }
    }

    val filteredContacts = remember(search, contacts) {
        val cleanQuery = PersianTextNormalizer.normalizeDigits(search.trim())
        if (cleanQuery.isBlank()) contacts
        else contacts.filter {
            PersianTextNormalizer.normalizeDigits(it.name).contains(cleanQuery, ignoreCase = true) ||
                PersianTextNormalizer.normalizeDigits(it.phoneNumber).contains(cleanQuery, ignoreCase = true) ||
                it.normalizedNumber.contains(cleanQuery, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "انتخاب مخاطبین",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (checkedPhones.isEmpty()) "تکی یا چندتایی برای ارسال گروهی انتخاب کنید"
                            else "${toPersianDigits(checkedPhones.size.toString())} مخاطب انتخاب‌شده",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "بستن")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (!hasContactsPermission) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "برای نمایش لیست مخاطبین گوشی، مجوز دسترسی به مخاطبین لازم است.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = onRequestPermissions) {
                                Text("فعال‌سازی دسترسی مخاطبین")
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("جستجوی نام یا شماره مخاطب...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (filteredContacts.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "مخاطبی یافت نشد",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredContacts, key = { "${it.normalizedNumber}_${it.phoneNumber}" }) { contact ->
                                val cleanPhone = SecurityLockHelper.sanitizeSmsRecipient(contact.phoneNumber)
                                val isChecked = cleanPhone in checkedPhones
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = if (isChecked) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                    else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isChecked) checkedPhones.remove(cleanPhone)
                                            else if (cleanPhone.isNotBlank()) checkedPhones.add(cleanPhone)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (contact.hasRealName) {
                                                    contact.name.trim().take(1)
                                                } else {
                                                    "#"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (contact.hasRealName) {
                                                Text(
                                                    text = contact.name.trim(),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = contact.phoneNumber,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            textDirection = TextDirection.Ltr
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            } else {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = contact.phoneNumber,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            textDirection = TextDirection.Ltr
                                                        ),
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = {
                                                if (isChecked) checkedPhones.remove(cleanPhone)
                                                else if (cleanPhone.isNotBlank()) checkedPhones.add(cleanPhone)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("انصراف")
                        }
                        Button(
                            onClick = {
                                val chosen = contacts.filter {
                                    SecurityLockHelper.sanitizeSmsRecipient(it.phoneNumber) in checkedPhones
                                }
                                onConfirmSelection(chosen)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("contact_picker_confirm_button")
                        ) {
                            Text("تأیید (${toPersianDigits(checkedPhones.size.toString())})")
                        }
                    }
                }
            }
        }
    }
}
