@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.lnight.valence.features.contacts.impl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.Contact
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
import com.lnight.valence.core.uitheme.R as ThemeR
import com.lnight.valence.core.uitheme.components.ValenceTrustState as ThemeTrustState

private val FAST_SCROLL_BUBBLE_OFFSET_X = (-35).dp
private val FAST_SCROLL_BUBBLE_ENTER_OFFSET_X = 28.dp
private val FAST_SCROLL_BUBBLE_RADIUS = 28.dp
private val FAST_SCROLL_BUBBLE_SIZE = 56.dp
private val FAST_SCROLL_RAIL_CENTER_OFFSET_Y = (-48).dp
private const val FAST_SCROLL_EMPTY_LETTER_ALPHA = 0.35f
private const val FAST_SCROLL_RAIL_IDLE_ALPHA = 0.82f
private const val FAST_SCROLL_ACTIVE_LETTER_SCALE = 1.4f
private const val FAST_SCROLL_BUBBLE_INITIAL_SCALE = 0.3f
private const val FAST_SCROLL_BUBBLE_LETTER_INITIAL_SCALE = 0.55f
private const val FAST_SCROLL_BUBBLE_LETTER_EXIT_SCALE = 0.75f
private const val FAST_SCROLL_BUBBLE_TEXT_SCALE_X = 1.15f
private const val FAST_SCROLL_BUBBLE_ENTER_DURATION_MILLIS = 150
private const val FAST_SCROLL_BUBBLE_EXIT_DURATION_MILLIS = 160
private const val FAST_SCROLL_BUBBLE_SHADOW_ELEVATION_DP = 4
private const val FAST_SCROLL_LETTER_ENTER_DURATION_MILLIS = 60
private const val FAST_SCROLL_LETTER_EXIT_DURATION_MILLIS = 90
private const val FAST_SCROLL_BUBBLE_LETTER_FONT_SIZE_SP = 26
private const val FAST_SCROLL_RAIL_HALF_FACTOR = 2f
private const val FAST_SCROLL_BUBBLE_POSITION_DURATION_MILLIS = 140
private const val CONTACTS_EMPTY_EMBLEM_ROTATION_MILLIS = 40_000

@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onAction: (ContactsUiAction) -> Unit,
    onAddContact: () -> Unit,
    onSettings: () -> Unit,
    onOpenContact: (ContactId) -> Unit,
    modifier: Modifier = Modifier,
    scrollToTopRequest: Int = 0,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopRequest) {
        if (scrollToTopRequest > 0) listState.animateScrollToItem(0)
    }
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
            IconButton(onClick = { onAction(ContactsUiAction.CloseSearch) }) {
                Icon(
                    painterResource(ThemeR.drawable.ic_symbol_arrow_back),
                    stringResource(R.string.contacts_close_search),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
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
                        IconButton(onClick = { onAction(ContactsUiAction.UpdateSearch("")) }) {
                            Icon(
                                painterResource(ThemeR.drawable.ic_symbol_close),
                                stringResource(R.string.contacts_clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                stringResource(R.string.contacts_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(onClick = { onAction(ContactsUiAction.ToggleSearch) }) {
                Icon(
                    painterResource(ThemeR.drawable.ic_symbol_search),
                    stringResource(R.string.contacts_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onSettings) {
                Icon(
                    painterResource(ThemeR.drawable.ic_symbol_settings),
                    stringResource(R.string.contacts_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
        modifier = Modifier.fillMaxSize().testTag("contacts-directory-list"),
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
                Box(
                    Modifier.fillParentMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.searchQuery.isNotBlank()) {
                        EmptySearchResult()
                    } else {
                        EmptyContacts(
                            onAddContact = onAddContact,
                            blockedLabel = blockedLabel.takeIf { state.blockedContacts.isNotEmpty() },
                            onShowBlockedContacts = { onAction(ContactsUiAction.ShowBlockedContacts) },
                        )
                    }
                }
            }
        }
        state.sections.forEach { section ->
            item(key = "contacts-section-header-${section.letter}") {
                ContactSectionHeader(section.letter)
            }
            item(key = "contacts-section-${section.letter}") {
                ContactSectionCard(section, onAction, onOpenContact)
            }
        }
        if (hasContacts && state.blockedContacts.isNotEmpty()) {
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_star),
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.contacts_favorites),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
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
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ContactAvatar(entry, 60.dp)
                        Text(
                            entry.contact.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactSectionHeader(letter: Char) {
    Text(
        letter.toString(),
        Modifier.padding(start = 4.dp, top = 2.dp, bottom = 0.dp).testTag("contacts-section-header-$letter"),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ContactSectionCard(
    section: ContactSection,
    onAction: (ContactsUiAction) -> Unit,
    onOpenContact: (ContactId) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            section.entries.forEachIndexed { index, entry ->
                ContactRow(entry, onAction, onOpenContact)
                if (index < section.entries.lastIndex) {
                    HorizontalDivider(
                        Modifier.padding(start = 72.dp, end = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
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
            .clip(RoundedCornerShape(8.dp))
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
            ContactRowStatus(entry)
        }
        if (entry.favorite) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_star),
                stringResource(R.string.contacts_favorite_accessibility),
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(onClick = { onAction(ContactsUiAction.ShowContactActions(entry)) }) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_more_vert),
                stringResource(R.string.contacts_more_actions, entry.contact.displayName),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ContactRowStatus(entry: ContactDirectoryEntry) {
    if (entry.contact.trustState == ContactTrustState.CHANGED) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_warning),
                null,
                Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Text(
                stringResource(R.string.contacts_identity_changed),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    } else if (entry.mutedUntilMillis != null) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_notifications_off),
                null,
                Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@Composable
private fun ContactAvatar(
    entry: ContactDirectoryEntry,
    size: androidx.compose.ui.unit.Dp,
) {
    ContactAvatar(entry.contact, size)
}

@Composable
private fun ContactAvatar(
    contact: Contact,
    size: androidx.compose.ui.unit.Dp,
    showTrustBadge: Boolean = true,
) {
    val name = contact.displayName
    val initials =
        name
            .trim()
            .split(Regex("\\s+"))
            .take(2)
            .mapNotNull { it.firstOrNull() }
            .joinToString("")
            .uppercase()
    val badge =
        if (showTrustBadge) {
            when (contact.trustState) {
                ContactTrustState.VERIFIED -> ValenceAvatarBadge.Verified
                ContactTrustState.CHANGED -> ValenceAvatarBadge.Changed
                else -> null
            }
        } else {
            null
        }
    ValenceAvatar(
        initials = initials,
        size = size,
        shape = ValenceAvatarShape.Cookie,
        pastel =
            ValencePastel.entries[
                contact.id.value
                    .hashCode()
                    .mod(ValencePastel.entries.size),
            ],
        badge = badge,
    )
}

@Composable
private fun EmptyContacts(
    onAddContact: () -> Unit,
    blockedLabel: String?,
    onShowBlockedContacts: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "contacts-empty-emblem")
    val emblemRotation by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(CONTACTS_EMPTY_EMBLEM_ROTATION_MILLIS, easing = LinearEasing),
                ),
            label = "contacts-empty-emblem-rotation",
        )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyContactsEmblem(emblemRotation)
        Text(
            stringResource(R.string.contacts_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(R.string.contacts_empty_subtitle),
            Modifier.widthIn(max = 280.dp).padding(top = 10.dp, bottom = 24.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        FilledTonalButton(onClick = onAddContact) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(ThemeR.drawable.ic_symbol_person_add),
                    null,
                    Modifier.size(22.dp),
                )
                Text(
                    stringResource(R.string.contacts_empty_add),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (blockedLabel != null) {
            BlockedContactsCard(
                label = blockedLabel,
                onClick = onShowBlockedContacts,
                modifier = Modifier.padding(top = 32.dp),
            )
        }
    }
}

@Composable
private fun EmptyContactsEmblem(rotation: Float) {
    Box(
        Modifier.padding(bottom = 26.dp).size(128.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation }
                .background(MaterialTheme.colorScheme.secondaryContainer, ValenceCookieShape),
        )
        Icon(
            painterResource(ThemeR.drawable.ic_symbol_person_add),
            null,
            Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_block),
                null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                painterResource(ThemeR.drawable.ic_symbol_chevron_right),
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ContactsFastScroller(
    sections: List<ContactSection>,
    listState: LazyListState,
    favoriteItemVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val sectionLetters = sections.map(ContactSection::letter)
    val availableLetters = ('A'..'Z').toList() + '#'
    val fastScrollDescription = stringResource(R.string.contacts_fast_scroll_description)
    var railSize by remember { mutableStateOf(IntSize.Zero) }
    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var previousLetter by remember { mutableStateOf<Char?>(null) }
    var activeSectionIndex by remember { mutableIntStateOf(-1) }
    val bubbleOffsetY = fastScrollerBubbleOffsetY(activeLetter, availableLetters, railSize)
    val railColor by
        animateColorAsState(
            targetValue =
                if (activeLetter == null) {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = FAST_SCROLL_RAIL_IDLE_ALPHA)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            animationSpec = tween(200),
            label = "contacts-fast-scroll-rail-color",
        )
    val firstSectionItem = if (favoriteItemVisible) 1 else 0
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 8.dp, bottom = 104.dp, end = 3.dp)
                .width(24.dp)
                .clip(CircleShape)
                .background(railColor)
                .padding(vertical = 8.dp)
                .onSizeChanged { railSize = it }
                .semantics { contentDescription = fastScrollDescription }
                .contactFastScrollerInput(sectionLetters, railSize, availableLetters) {
                    activeLetter = it
                },
            contentAlignment = Alignment.Center,
        ) {
            FastScrollerRailLetters(availableLetters, sectionLetters, activeLetter) { activeLetter = it }
            ScrollToContactLetter(
                activeLetter,
                sectionLetters,
                previousLetter,
                firstSectionItem,
                listState,
                onPreviousLetterChange = { previousLetter = it },
                onSectionIndexChange = { activeSectionIndex = it },
            )
        }
        FastScrollerLetterBubble(
            activeLetter,
            activeSectionIndex,
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = FAST_SCROLL_BUBBLE_OFFSET_X, y = bubbleOffsetY),
        )
    }
}

@Composable
private fun fastScrollerBubbleOffsetY(
    activeLetter: Char?,
    availableLetters: List<Char>,
    railSize: IntSize,
): Dp {
    val density = LocalDensity.current
    val targetLetterOffsetY =
        activeLetter?.let { letter ->
            val letterIndex = availableLetters.indexOf(letter)
            val letterPosition = letterIndex.toFloat() / (availableLetters.size - 1)
            val targetOffset = railSize.height * (letterPosition - 0.5f)
            val bubbleRadius = with(density) { FAST_SCROLL_BUBBLE_RADIUS.toPx() }
            val maxOffset = (railSize.height / FAST_SCROLL_RAIL_HALF_FACTOR - bubbleRadius).coerceAtLeast(0f)
            with(density) { targetOffset.coerceIn(-maxOffset, maxOffset).toDp() }
        } ?: 0.dp
    return animateDpAsState(
        targetValue = FAST_SCROLL_RAIL_CENTER_OFFSET_Y + targetLetterOffsetY,
        animationSpec = tween(FAST_SCROLL_BUBBLE_POSITION_DURATION_MILLIS),
        label = "contacts-fast-scroll-bubble-position",
    ).value
}

@Composable
private fun FastScrollerRailLetters(
    availableLetters: List<Char>,
    sectionLetters: List<Char>,
    activeLetter: Char?,
    onLetterSelected: (Char) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        availableLetters.forEach { letter ->
            val enabled = letter in sectionLetters
            val isActive = activeLetter == letter
            val letterScale by animateFloatAsState(
                targetValue = if (isActive) FAST_SCROLL_ACTIVE_LETTER_SCALE else 1f,
                animationSpec = spring(stiffness = 520f),
                label = "contacts-fast-scroll-letter-scale",
            )
            Text(
                letter.toString(),
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else FAST_SCROLL_EMPTY_LETTER_ALPHA)
                    .scale(letterScale)
                    .clickable(enabled = enabled) { onLetterSelected(letter) },
                fontSize = 10.5.sp,
                lineHeight = 10.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color =
                    if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ScrollToContactLetter(
    activeLetter: Char?,
    sectionLetters: List<Char>,
    previousLetter: Char?,
    firstSectionItem: Int,
    listState: LazyListState,
    onPreviousLetterChange: (Char) -> Unit,
    onSectionIndexChange: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(activeLetter, sectionLetters) {
        val letter = activeLetter ?: return@LaunchedEffect
        val sectionIndex = sectionLetters.indexOf(letter)
        if (sectionIndex >= 0) {
            if (previousLetter != letter) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreviousLetterChange(letter)
            }
            onSectionIndexChange(sectionIndex)
            listState.animateScrollToItem(firstSectionItem + sectionIndex * 2)
        }
    }
}

@Composable
private fun FastScrollerLetterBubble(
    activeLetter: Char?,
    activeSectionIndex: Int,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = activeLetter != null && activeSectionIndex >= 0,
        enter =
            slideInHorizontally(animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f)) {
                with(density) { FAST_SCROLL_BUBBLE_ENTER_OFFSET_X.roundToPx() }
            } +
                scaleIn(
                    initialScale = FAST_SCROLL_BUBBLE_INITIAL_SCALE,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                ) +
                fadeIn(tween(FAST_SCROLL_BUBBLE_ENTER_DURATION_MILLIS)),
        exit =
            scaleOut(
                targetScale = FAST_SCROLL_BUBBLE_INITIAL_SCALE,
                animationSpec = tween(FAST_SCROLL_BUBBLE_EXIT_DURATION_MILLIS),
            ) + fadeOut(tween(FAST_SCROLL_BUBBLE_ENTER_DURATION_MILLIS)),
        modifier = modifier,
    ) {
        Surface(
            Modifier.size(FAST_SCROLL_BUBBLE_SIZE).testTag("contacts-fast-scroll-active-letter"),
            shape = ValenceCookieShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = FAST_SCROLL_BUBBLE_SHADOW_ELEVATION_DP.dp,
        ) {
            AnimatedContent(
                targetState = activeLetter,
                transitionSpec = {
                    (
                        scaleIn(
                            initialScale = FAST_SCROLL_BUBBLE_LETTER_INITIAL_SCALE,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                        ) + fadeIn(tween(FAST_SCROLL_LETTER_ENTER_DURATION_MILLIS))
                    ) togetherWith (
                        scaleOut(
                            targetScale = FAST_SCROLL_BUBBLE_LETTER_EXIT_SCALE,
                            animationSpec = tween(FAST_SCROLL_LETTER_EXIT_DURATION_MILLIS),
                        ) + fadeOut(tween(FAST_SCROLL_LETTER_EXIT_DURATION_MILLIS))
                    )
                },
                label = "contacts-fast-scroll-letter-pop",
            ) { letter ->
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.contacts_fast_scroll_active_letter, letter?.toString().orEmpty()),
                        Modifier.graphicsLayer { scaleX = FAST_SCROLL_BUBBLE_TEXT_SCALE_X },
                        fontSize = FAST_SCROLL_BUBBLE_LETTER_FONT_SIZE_SP.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

private fun Modifier.contactFastScrollerInput(
    sectionLetters: List<Char>,
    railSize: IntSize,
    availableLetters: List<Char>,
    onActiveLetterChange: (Char?) -> Unit,
): Modifier =
    pointerInput(sectionLetters, railSize) {
        detectDragGestures(
            onDragStart = { offset ->
                onActiveLetterChange(letterAt(offset.y, railSize.height, availableLetters))
            },
            onDragEnd = { onActiveLetterChange(null) },
            onDragCancel = { onActiveLetterChange(null) },
            onDrag = { change, _ ->
                onActiveLetterChange(letterAt(change.position.y, railSize.height, availableLetters))
            },
        )
    }.pointerInput(sectionLetters, railSize) {
        detectTapGestures(
            onPress = { offset ->
                onActiveLetterChange(letterAt(offset.y, railSize.height, availableLetters))
                tryAwaitRelease()
                onActiveLetterChange(null)
            },
        )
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
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ContactAvatar(selected, 52.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            selected.contact.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        ValenceTrustPill(selected.contact.trustState.toThemeState())
                    }
                }
                ContactAction(ThemeR.drawable.ic_symbol_chat, R.string.contacts_open_chat) {
                    onAction(ContactsUiAction.OpenSelectedContact)
                }
                ContactAction(
                    ThemeR.drawable.ic_symbol_star,
                    if (selected.favorite) R.string.contacts_unfavorite else R.string.contacts_favorite,
                ) {
                    onAction(ContactsUiAction.ToggleFavorite)
                }
                ContactAction(ThemeR.drawable.ic_symbol_edit, R.string.contacts_rename) {
                    onAction(ContactsUiAction.RequestRename)
                }
                if (selected.conversationId != null) {
                    ContactAction(
                        if (selected.mutedUntilMillis == null) {
                            ThemeR.drawable.ic_symbol_notifications_active
                        } else {
                            ThemeR.drawable.ic_symbol_notifications_off
                        },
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
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ContactAction(ThemeR.drawable.ic_symbol_block, R.string.contacts_block) {
                    onAction(ContactsUiAction.RequestBlock)
                }
                ContactAction(
                    ThemeR.drawable.ic_symbol_delete,
                    R.string.contacts_delete,
                    MaterialTheme.colorScheme.error,
                ) {
                    onAction(ContactsUiAction.RequestDelete)
                }
            }
        }
    }
    if (state.blockedSheetVisible) {
        ModalBottomSheet(onDismissRequest = { onAction(ContactsUiAction.DismissBlockedContacts) }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    stringResource(R.string.contacts_blocked_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.contacts_blocked_sheet_description),
                    Modifier.padding(top = 8.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.blockedContacts.isEmpty()) {
                    Text(
                        stringResource(R.string.contacts_blocked_empty),
                        Modifier.padding(vertical = 20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        state.blockedContacts.forEach { contact ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                ContactAvatar(contact, 42.dp, showTrustBadge = false)
                                Text(
                                    contact.displayName,
                                    Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FilledTonalButton(
                                    onClick = { onAction(ContactsUiAction.Unblock(contact.id)) },
                                    modifier = Modifier.height(40.dp),
                                    shape = RoundedCornerShape(50.dp),
                                ) {
                                    Text(stringResource(R.string.contacts_unblock))
                                }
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
    iconResource: Int,
    labelResource: Int,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painterResource(iconResource),
            null,
            Modifier.size(22.dp),
            tint = color,
        )
        Text(
            stringResource(labelResource),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
        )
    }
}
