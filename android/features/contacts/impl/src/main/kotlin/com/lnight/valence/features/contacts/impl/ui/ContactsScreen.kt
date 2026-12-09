@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.lnight.valence.features.contacts.impl.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.ValenceAvatarBadge
import com.lnight.valence.core.uitheme.components.ValenceAvatarShape
import com.lnight.valence.core.uitheme.components.ValencePastel
import com.lnight.valence.core.uitheme.components.ValenceTrustPill
import com.lnight.valence.features.contacts.impl.R
import com.lnight.valence.features.contacts.impl.domain.ContactSection
import com.lnight.valence.features.contacts.impl.presentation.ContactsError
import com.lnight.valence.features.contacts.impl.presentation.ContactsUiAction
import com.lnight.valence.features.contacts.impl.presentation.ContactsUiState
import kotlinx.coroutines.launch
import com.lnight.valence.core.uitheme.R as ThemeR
import com.lnight.valence.core.uitheme.components.ValenceTrustState as ThemeTrustState

@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onAction: (ContactsUiAction) -> Unit,
    onAddContact: () -> Unit,
    onSettings: () -> Unit,
    onOpenContact: (ContactId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val visibleFavorites = state.favorites.takeIf { state.searchQuery.isBlank() && !state.searchOpen }.orEmpty()
    val blockedLabel = stringResource(R.string.contacts_blocked_count, state.blockedContacts.size)
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ContactsTopBar(
            state = state,
            onAction = onAction,
            onSettings = onSettings,
        )
        state.error?.let { error ->
            Text(
                text =
                    stringResource(
                        when (error) {
                            ContactsError.LoadFailed, ContactsError.ActionFailed -> R.string.contacts_action_failed
                        },
                    ),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Box(Modifier.weight(1f)) {
            ContactsList(
                state = state,
                favorites = visibleFavorites,
                listState = listState,
                onAction = onAction,
                onAddContact = onAddContact,
                onOpenContact = onOpenContact,
                blockedLabel = blockedLabel,
            )
            if (state.sections.isNotEmpty() && state.searchQuery.isBlank()) {
                ContactsFastScroller(
                    sections = state.sections,
                    listState = listState,
                    favoriteItemVisible = visibleFavorites.isNotEmpty(),
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
    ContactActionOverlays(state, onAction)
}

@Composable
@Suppress("LongMethod")
private fun ContactsTopBar(
    state: ContactsUiState,
    onAction: (ContactsUiAction) -> Unit,
    onSettings: () -> Unit,
) {
    val searchTextState = rememberTextFieldState(state.searchQuery)
    LaunchedEffect(state.searchQuery) {
        if (searchTextState.text.toString() != state.searchQuery) {
            searchTextState.edit { replace(0, length, state.searchQuery) }
        }
    }
    LaunchedEffect(searchTextState.text) {
        val value = searchTextState.text.toString()
        if (value != state.searchQuery) {
            onAction(ContactsUiAction.UpdateSearch(value))
        }
    }
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.searchOpen) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_arrow_back),
                stringResource(R.string.contacts_close_search),
                Modifier.size(24.dp).clickable { onAction(ContactsUiAction.CloseSearch) },
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                Modifier.weight(1f).height(48.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(ThemeR.drawable.ic_symbol_search),
                        null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BasicTextField(
                        state = searchTextState,
                        modifier = Modifier.weight(1f),
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        decorator = { inner ->
                            if (state.searchQuery.isEmpty()) {
                                Text(
                                    stringResource(R.string.contacts_search),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            inner()
                        },
                    )
                    if (state.searchQuery.isNotEmpty()) {
                        Icon(
                            painterResource(ThemeR.drawable.ic_symbol_close),
                            stringResource(R.string.contacts_clear_search),
                            Modifier.size(20.dp).clickable {
                                onAction(ContactsUiAction.UpdateSearch(""))
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            Text(
                stringResource(R.string.contacts_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_search),
                stringResource(R.string.contacts_search),
                Modifier.size(24.dp).clickable { onAction(ContactsUiAction.ToggleSearch) },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_settings),
                stringResource(R.string.contacts_settings),
                Modifier.size(24.dp).clickable(onClick = onSettings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ContactsList(
    state: ContactsUiState,
    favorites: List<ContactDirectoryEntry>,
    listState: LazyListState,
    onAction: (ContactsUiAction) -> Unit,
    onAddContact: () -> Unit,
    onOpenContact: (ContactId) -> Unit,
    blockedLabel: String,
) {
    val hasContacts = state.sections.isNotEmpty()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 38.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (favorites.isNotEmpty()) {
            item(key = "contacts-favorites") {
                FavoritesStrip(favorites, onAction, onOpenContact)
            }
        }
        if (!hasContacts && !state.isLoading) {
            item(key = "contacts-empty") {
                if (state.searchQuery.isNotBlank()) {
                    EmptySearchResult()
                } else {
                    EmptyContacts(onAddContact)
                }
            }
        }
        state.sections.forEach { section ->
            item(key = "contacts-section-${section.letter}") {
                ContactSectionCard(section, onAction, onOpenContact)
            }
        }
        if (state.blockedContacts.isNotEmpty()) {
            item(key = "contacts-blocked") {
                BlockedContactsCard(blockedLabel) {
                    onAction(ContactsUiAction.ShowBlockedContacts)
                }
            }
        }
    }
}

@Composable
private fun FavoritesStrip(
    favorites: List<ContactDirectoryEntry>,
    onAction: (ContactsUiAction) -> Unit,
    onOpenContact: (ContactId) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.contacts_favorites),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 2.dp),
        ) {
            items(favorites, key = { "favorite-${it.contact.id.value}" }) { entry ->
                Surface(
                    Modifier.width(88.dp).height(112.dp).combinedClickable(
                        onClick = { onOpenContact(entry.contact.id) },
                        onLongClick = { onAction(ContactsUiAction.ShowContactActions(entry)) },
                    ),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(
                        Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ContactAvatar(entry, 64.dp)
                        Text(
                            entry.contact.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactSectionCard(
    section: ContactSection,
    onAction: (ContactsUiAction) -> Unit,
    onOpenContact: (ContactId) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Text(
                section.letter.toString(),
                Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            section.entries.forEach { entry ->
                ContactRow(entry, onAction, onOpenContact)
            }
        }
    }
}

@Composable
private fun ContactRow(
    entry: ContactDirectoryEntry,
    onAction: (ContactsUiAction) -> Unit,
    onOpenContact: (ContactId) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { onOpenContact(entry.contact.id) },
                onLongClick = { onAction(ContactsUiAction.ShowContactActions(entry)) },
            ).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ContactAvatar(entry, 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                entry.contact.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ValenceTrustPill(entry.contact.trustState.toThemeState())
                if (entry.mutedUntilMillis != null) {
                    Text(
                        stringResource(R.string.contacts_muted_status),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (entry.favorite) {
            Text(
                stringResource(R.string.contacts_favorite_symbol),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 16.sp,
            )
        }
        Icon(
            painterResource(ThemeR.drawable.ic_symbol_more_vert),
            stringResource(R.string.contacts_open_chat),
            Modifier.size(22.dp).clickable {
                onAction(ContactsUiAction.ShowContactActions(entry))
            },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContactAvatar(
    entry: ContactDirectoryEntry,
    size: androidx.compose.ui.unit.Dp,
) {
    val name = entry.contact.displayName
    val initials =
        name
            .trim()
            .split(Regex("\\s+"))
            .take(2)
            .mapNotNull { it.firstOrNull() }
            .joinToString("")
            .uppercase()
    val badge =
        when (entry.contact.trustState) {
            ContactTrustState.VERIFIED -> ValenceAvatarBadge.Verified
            ContactTrustState.CHANGED -> ValenceAvatarBadge.Changed
            else -> null
        }
    ValenceAvatar(
        initials = initials,
        size = size,
        shape = ValenceAvatarShape.Cookie,
        pastel =
            ValencePastel.entries[
                entry.contact.id.value
                    .hashCode()
                    .mod(ValencePastel.entries.size),
            ],
        badge = badge,
    )
}

@Composable
private fun EmptyContacts(onAddContact: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    Modifier.size(64.dp),
                    shape = ValenceCookieShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(ThemeR.drawable.ic_symbol_person_add),
                            null,
                            Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Text(
                    stringResource(R.string.contacts_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FilledTonalButton(onClick = onAddContact) {
                    Text(stringResource(R.string.contacts_empty_add))
                }
            }
        }
    }
}

@Composable
private fun EmptySearchResult() {
    Text(
        stringResource(R.string.contacts_search_no_results),
        Modifier.fillMaxWidth().padding(vertical = 44.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BlockedContactsCard(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_arrow_back),
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ContactsFastScroller(
    sections: List<ContactSection>,
    listState: LazyListState,
    favoriteItemVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val sectionLetters = sections.map(ContactSection::letter)
    val availableLetters = ('A'..'Z').toList() + '#'
    val fastScrollDescription = stringResource(R.string.contacts_fast_scroll_description)
    var railSize by remember { mutableStateOf(IntSize.Zero) }
    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var previousLetter by remember { mutableStateOf<Char?>(null) }
    var activeSectionIndex by remember { mutableIntStateOf(-1) }
    val activeLetterOffsetY =
        activeLetter?.let { letter ->
            val letterIndex = availableLetters.indexOf(letter)
            val position = letterIndex.toFloat() / (availableLetters.size - 1) - 0.5f
            with(LocalDensity.current) { (railSize.height * position).toDp() }
        } ?: 0.dp
    val sectionItemOffset = if (favoriteItemVisible) 1 else 0
    Box(
        modifier
            .fillMaxHeight()
            .padding(top = 8.dp, bottom = 104.dp, end = 3.dp)
            .width(22.dp)
            .onSizeChanged { railSize = it }
            .semantics { contentDescription = fastScrollDescription }
            .pointerInput(sectionLetters, railSize) {
                detectDragGestures(
                    onDragStart = { offset ->
                        activeLetter = letterAt(offset.y, railSize.height, availableLetters)
                    },
                    onDragEnd = { activeLetter = null },
                    onDragCancel = { activeLetter = null },
                    onDrag = { change, _ ->
                        activeLetter = letterAt(change.position.y, railSize.height, availableLetters)
                    },
                )
            }.pointerInput(sectionLetters, railSize) {
                detectTapGestures(
                    onPress = { offset ->
                        activeLetter = letterAt(offset.y, railSize.height, availableLetters)
                        tryAwaitRelease()
                        activeLetter = null
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            availableLetters.forEach { letter ->
                val enabled = letter in sectionLetters
                Text(
                    letter.toString(),
                    Modifier.weight(1f).fillMaxWidth().clickable(enabled = enabled) {
                        activeLetter = letter
                    },
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = if (activeLetter == letter) FontWeight.Bold else FontWeight.Medium,
                    color =
                        if (activeLetter ==
                            letter
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        LaunchedEffect(activeLetter, sectionLetters) {
            val letter = activeLetter ?: return@LaunchedEffect
            val sectionIndex = sectionLetters.indexOf(letter)
            if (sectionIndex >= 0) {
                if (previousLetter != letter) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    previousLetter = letter
                }
                activeSectionIndex = sectionIndex
                scope.launch { listState.animateScrollToItem(sectionItemOffset + sectionIndex) }
            }
        }
        AnimatedVisibility(
            visible = activeLetter != null && activeSectionIndex >= 0,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = (-64).dp, y = activeLetterOffsetY),
        ) {
            Surface(
                Modifier.size(56.dp).testTag("contacts-fast-scroll-active-letter"),
                shape = ValenceCookieShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.contacts_fast_scroll_active_letter, activeLetter?.toString().orEmpty()),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

private fun letterAt(
    y: Float,
    height: Int,
    letters: List<Char>,
): Char {
    if (height <= 0) return letters.first()
    val index = ((y / height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
    return letters[index]
}

private fun ContactTrustState.toThemeState(): ThemeTrustState =
    when (this) {
        ContactTrustState.VERIFIED -> ThemeTrustState.Verified
        ContactTrustState.CHANGED -> ThemeTrustState.Changed
        ContactTrustState.PENDING_TOFU, ContactTrustState.TOFU -> ThemeTrustState.Unverified
    }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun ContactActionOverlays(
    state: ContactsUiState,
    onAction: (ContactsUiAction) -> Unit,
) {
    val selected = state.selectedContact
    if (state.actionsVisible && selected != null) {
        ModalBottomSheet(onDismissRequest = { onAction(ContactsUiAction.DismissContactActions) }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ContactAction(R.string.contacts_open_chat) { onAction(ContactsUiAction.OpenSelectedContact) }
                ContactAction(if (selected.favorite) R.string.contacts_unfavorite else R.string.contacts_favorite) {
                    onAction(ContactsUiAction.ToggleFavorite)
                }
                ContactAction(R.string.contacts_rename) { onAction(ContactsUiAction.RequestRename) }
                if (selected.conversationId != null) {
                    ContactAction(
                        if (selected.mutedUntilMillis ==
                            null
                        ) {
                            R.string.contacts_mute
                        } else {
                            R.string.contacts_unmute
                        },
                    ) {
                        onAction(ContactsUiAction.ToggleMute)
                    }
                }
                ContactAction(R.string.contacts_block) { onAction(ContactsUiAction.RequestBlock) }
                ContactAction(R.string.contacts_delete) { onAction(ContactsUiAction.RequestDelete) }
            }
        }
    }
    if (state.blockedSheetVisible) {
        ModalBottomSheet(onDismissRequest = { onAction(ContactsUiAction.DismissBlockedContacts) }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.contacts_blocked_sheet_title), style = MaterialTheme.typography.titleLarge)
                if (state.blockedContacts.isEmpty()) {
                    Text(stringResource(R.string.contacts_blocked_empty))
                } else {
                    state.blockedContacts.forEach { contact ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(contact.displayName, Modifier.weight(1f))
                            TextButton(onClick = { onAction(ContactsUiAction.Unblock(contact.id)) }) {
                                Text(stringResource(R.string.contacts_unblock))
                            }
                        }
                    }
                }
            }
        }
    }
    if (state.renameVisible && selected != null) {
        AlertDialog(
            onDismissRequest = { onAction(ContactsUiAction.DismissRename) },
            title = { Text(stringResource(R.string.contacts_rename_title)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = state.renameValue,
                    onValueChange = { onAction(ContactsUiAction.UpdateRename(it)) },
                    label = { Text(stringResource(R.string.contacts_rename_label)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = { onAction(ContactsUiAction.ConfirmRename) }) {
                    Text(stringResource(R.string.contacts_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ContactsUiAction.DismissRename) }) {
                    Text(stringResource(R.string.contacts_cancel))
                }
            },
        )
    }
    if (state.blockConfirmationVisible && selected != null) {
        AlertDialog(
            onDismissRequest = { onAction(ContactsUiAction.DismissBlockConfirmation) },
            title = { Text(stringResource(R.string.contacts_block_title, selected.contact.displayName)) },
            text = { Text(stringResource(R.string.contacts_block_message)) },
            confirmButton = {
                TextButton(onClick = { onAction(ContactsUiAction.ConfirmBlock) }) {
                    Text(stringResource(R.string.contacts_confirm_block))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ContactsUiAction.DismissBlockConfirmation) }) {
                    Text(stringResource(R.string.contacts_cancel))
                }
            },
        )
    }
    if (state.deleteConfirmationVisible && selected != null) {
        AlertDialog(
            onDismissRequest = { onAction(ContactsUiAction.DismissDeleteConfirmation) },
            title = { Text(stringResource(R.string.contacts_delete_title, selected.contact.displayName)) },
            text = { Text(stringResource(R.string.contacts_delete_message)) },
            confirmButton = {
                TextButton(onClick = { onAction(ContactsUiAction.ConfirmDelete) }) {
                    Text(stringResource(R.string.contacts_confirm_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ContactsUiAction.DismissDeleteConfirmation) }) {
                    Text(stringResource(R.string.contacts_cancel))
                }
            },
        )
    }
}

@Composable
private fun ContactAction(
    labelResource: Int,
    onClick: () -> Unit,
) {
    Text(
        stringResource(labelResource),
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}
