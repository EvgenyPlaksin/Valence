package com.lnight.valence.features.settings.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.OwnInviteResult
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.OwnInviteRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.features.settings.impl.domain.CanEnableAppLockUseCase
import com.lnight.valence.features.settings.impl.domain.GetOwnInviteUseCase
import com.lnight.valence.features.settings.impl.domain.ObserveBlockedContactsUseCase
import com.lnight.valence.features.settings.impl.domain.ObservePreferencesUseCase
import com.lnight.valence.features.settings.impl.domain.RotateDeliveryKeyUseCase
import com.lnight.valence.features.settings.impl.domain.UnblockContactUseCase
import com.lnight.valence.features.settings.impl.domain.UpdatePreferencesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val viewModelStore = ViewModelStore()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `selecting an accent disables dynamic color and persists the selection`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val viewModel = viewModel(preferencesRepository)
            viewModelStore.put("settings", viewModel)
            runCurrent()

            viewModel.onAction(SettingsUiAction.SelectAccent(AccentKey.RoyalBlue))
            advanceUntilIdle()

            assertFalse(preferencesRepository.preferences.value.dynamicColor)
            assertEquals(AccentKey.RoyalBlue, preferencesRepository.preferences.value.accentKey)
            assertEquals(AccentKey.RoyalBlue, viewModel.uiState.value.preferences.accentKey)
        }

    @Test
    fun `nickname changes update the invite after the save delay`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val ownInviteRepository = FakeOwnInviteRepository()
            val viewModel = viewModel(preferencesRepository, ownInviteRepository)
            viewModelStore.put("settings", viewModel)
            runCurrent()

            viewModel.onAction(SettingsUiAction.UpdateNickname("Maya"))
            advanceTimeBy(180)
            advanceUntilIdle()

            assertEquals("Maya", preferencesRepository.preferences.value.nickname)
            assertEquals("valence://invite/v1?n=Maya", viewModel.uiState.value.inviteLink)
        }

    @Test
    fun `saved nickname is used to assemble invite on initial load`() =
        runTest(dispatcher) {
            val preferencesRepository =
                FakePreferencesRepository(AppPreferences(nickname = "Alice"))
            val ownInviteRepository = FakeOwnInviteRepository()
            val viewModel = viewModel(preferencesRepository, ownInviteRepository)
            viewModelStore.put("settings", viewModel)

            advanceUntilIdle()

            assertEquals("Alice", ownInviteRepository.lastNickname)
            assertEquals("valence://invite/v1?n=Alice", viewModel.uiState.value.inviteLink)
        }

    @Test
    fun `nickname is capped at 32 characters and clearing it removes it from the invite`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val ownInviteRepository = FakeOwnInviteRepository()
            val viewModel = viewModel(preferencesRepository, ownInviteRepository)
            viewModelStore.put("settings", viewModel)
            runCurrent()

            viewModel.onAction(SettingsUiAction.UpdateNickname("N".repeat(40)))
            advanceTimeBy(180)
            advanceUntilIdle()

            assertEquals("N".repeat(32), preferencesRepository.preferences.value.nickname)
            assertEquals("N".repeat(32), ownInviteRepository.lastNickname)

            viewModel.onAction(SettingsUiAction.UpdateNickname(""))
            advanceTimeBy(180)
            advanceUntilIdle()

            assertNull(preferencesRepository.preferences.value.nickname)
            assertNull(ownInviteRepository.lastNickname)
            assertEquals("valence://invite/v1", viewModel.uiState.value.inviteLink)
        }

    @Test
    fun `successful key rotation emits a completion event`() =
        runTest(dispatcher) {
            val authRepository = FakeAuthRepository()
            val viewModel = viewModel(authRepository = authRepository)
            viewModelStore.put("settings", viewModel)
            runCurrent()
            val event = async { viewModel.events.first() }

            viewModel.onAction(SettingsUiAction.ShowRotateConfirmation)
            viewModel.onAction(SettingsUiAction.ConfirmRotateDeliveryKey)
            advanceUntilIdle()

            assertEquals(1, authRepository.rotateCalls)
            assertEquals(SettingsUiEvent.DeliveryKeyRotated, event.await())
            assertFalse(viewModel.uiState.value.isRotating)
            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `failed key rotation exposes a typed error without reporting success`() =
        runTest(dispatcher) {
            val authRepository = FakeAuthRepository(rotationResult = AuthOperationResult.NetworkFailure)
            val viewModel = viewModel(authRepository = authRepository)
            viewModelStore.put("settings", viewModel)
            runCurrent()

            viewModel.onAction(SettingsUiAction.ConfirmRotateDeliveryKey)
            advanceUntilIdle()

            assertEquals(1, authRepository.rotateCalls)
            assertFalse(viewModel.uiState.value.isRotating)
            assertEquals(SettingsError.RotationFailed, viewModel.uiState.value.error)
        }

    @Test
    fun `app lock stays disabled when device authentication is unavailable`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val viewModel =
                viewModel(
                    preferencesRepository = preferencesRepository,
                    appLockCapability = AppLockCapability { false },
                )
            viewModelStore.put("settings", viewModel)
            runCurrent()
            val event = async { viewModel.events.first() }

            viewModel.onAction(SettingsUiAction.SetAppLock(true))
            advanceUntilIdle()

            assertFalse(preferencesRepository.preferences.value.appLockEnabled)
            assertEquals(SettingsUiEvent.AppLockRequiresDeviceLock, event.await())
        }

    @Test
    fun `app lock persists when device authentication is available`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val viewModel =
                viewModel(
                    preferencesRepository = preferencesRepository,
                    appLockCapability = AppLockCapability { true },
                )
            viewModelStore.put("settings", viewModel)
            runCurrent()

            viewModel.onAction(SettingsUiAction.SetAppLock(true))
            advanceUntilIdle()

            assertTrue(preferencesRepository.preferences.value.appLockEnabled)
        }

    @Test
    fun `blocked contact can be unblocked from Settings`() =
        runTest(dispatcher) {
            val contactId = ContactId("blocked-contact")
            val contactRepository =
                FakeContactRepository(
                    listOf(
                        Contact(
                            id = contactId,
                            mailboxId =
                                com.lnight.valence.core.model
                                    .MailboxId("mailbox"),
                            displayName = "Maya",
                            createdAtMillis = 1L,
                            trustState = ContactTrustState.TOFU,
                            blocked = true,
                        ),
                    ),
                )
            val viewModel = viewModel(contacts = contactRepository)
            viewModelStore.put("settings", viewModel)
            advanceUntilIdle()

            viewModel.onAction(SettingsUiAction.ShowBlockedContacts)
            viewModel.onAction(SettingsUiAction.UnblockContact(contactId))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isBlockedContactsVisible)
            assertTrue(
                viewModel.uiState.value.blockedContacts
                    .isEmpty(),
            )
        }

    @Test
    fun `blocked contacts are observed when Settings opens`() =
        runTest(dispatcher) {
            val blockedContact =
                Contact(
                    id = ContactId("blocked-contact"),
                    mailboxId =
                        com.lnight.valence.core.model
                            .MailboxId("mailbox"),
                    displayName = "Maya",
                    createdAtMillis = 1L,
                    trustState = ContactTrustState.TOFU,
                    blocked = true,
                )
            val viewModel = viewModel(contacts = FakeContactRepository(listOf(blockedContact)))
            viewModelStore.put("settings", viewModel)

            advanceUntilIdle()

            assertEquals(listOf(blockedContact), viewModel.uiState.value.blockedContacts)
        }

    private fun viewModel(
        preferencesRepository: FakePreferencesRepository = FakePreferencesRepository(),
        ownInviteRepository: FakeOwnInviteRepository = FakeOwnInviteRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
        appLockCapability: AppLockCapability = AppLockCapability { true },
        contacts: FakeContactRepository = FakeContactRepository(),
    ) = SettingsViewModel(
        observePreferences = ObservePreferencesUseCase(preferencesRepository),
        updatePreferences = UpdatePreferencesUseCase(preferencesRepository),
        getOwnInvite = GetOwnInviteUseCase(ownInviteRepository),
        rotateDeliveryKey = RotateDeliveryKeyUseCase(authRepository),
        canEnableAppLock = CanEnableAppLockUseCase(appLockCapability),
        observeBlockedContacts = ObserveBlockedContactsUseCase(contacts),
        unblockContact = UnblockContactUseCase(contacts),
    )

    private class FakePreferencesRepository(
        initialPreferences: AppPreferences = AppPreferences(),
    ) : PreferencesRepository {
        val preferences = MutableStateFlow(initialPreferences)

        override fun observe(): Flow<AppPreferences> = preferences

        override suspend fun update(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult {
            preferences.value = transform(preferences.value)
            return PreferencesUpdateResult.Saved
        }
    }

    private class FakeOwnInviteRepository : OwnInviteRepository {
        var lastNickname: String? = null

        override suspend fun getOwnInvite(nickname: String?): OwnInviteResult {
            lastNickname = nickname
            return OwnInviteResult.Available("valence://invite/v1${nickname?.let { "?n=$it" }.orEmpty()}")
        }
    }

    private class FakeAuthRepository(
        private val rotationResult: AuthOperationResult = AuthOperationResult.Completed,
    ) : AuthRepository {
        var rotateCalls = 0

        override fun observeAccountState(): Flow<AuthAccountState> = emptyFlow()

        override suspend fun register(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun login(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun refreshSenderCertificate(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun maintainPreKeys(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun rotateDeliveryKey(): AuthOperationResult {
            rotateCalls += 1
            return rotationResult
        }
    }

    private class FakeContactRepository(
        initialContacts: List<Contact> = emptyList(),
    ) : ContactRepository {
        private val contacts = MutableStateFlow(initialContacts)

        override fun observeContacts(): Flow<List<Contact>> = contacts

        override suspend fun findContact(contactId: ContactId): Contact? = null

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult =
            ContactInvitePreviewResult.InvalidInvite

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult = ContactImportResult.InvalidInvite

        override suspend fun setBlocked(
            contactId: ContactId,
            blocked: Boolean,
        ): ContactMutationResult {
            contacts.value = contacts.value.map { if (it.id == contactId) it.copy(blocked = blocked) else it }
            return ContactMutationResult.Updated
        }
    }
}
