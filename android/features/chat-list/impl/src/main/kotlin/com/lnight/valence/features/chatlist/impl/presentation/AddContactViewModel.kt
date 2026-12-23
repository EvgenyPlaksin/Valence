package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.domain.AcceptImportedMessageRequestUseCase
import com.lnight.valence.features.chatlist.impl.domain.ImportContactInviteUseCase
import com.lnight.valence.features.chatlist.impl.domain.ParseContactInviteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AddContactViewModel
    @Inject
    constructor(
        private val parseContactInvite: ParseContactInviteUseCase,
        private val importContactInvite: ImportContactInviteUseCase,
        private val acceptImportedMessageRequest: AcceptImportedMessageRequestUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(AddContactUiState())
        val uiState = mutableUiState.asStateFlow()

        private val eventChannel = Channel<AddContactUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()
        private var previewJob: Job? = null

        fun onAction(action: AddContactUiAction) {
            when (action) {
                AddContactUiAction.AddContact -> addContact()
                AddContactUiAction.StartChat -> startChat()
                AddContactUiAction.Done -> navigateBack()
                else -> handleScreenAction(action)
            }
        }

        private fun handleScreenAction(action: AddContactUiAction) {
            when (action) {
                is AddContactUiAction.SelectTab -> selectTab(action.tab)
                is AddContactUiAction.UpdateInviteText -> updateInviteText(action.value)
                is AddContactUiAction.PasteInvite -> pasteInvite(action.value)
                is AddContactUiAction.UpdateDisplayName -> updateDisplayName(action.value)
                is AddContactUiAction.CameraPermissionChanged -> updateCameraPermission(action.granted)
                AddContactUiAction.ToggleTorch -> toggleTorch()
                is AddContactUiAction.QrCodeDetected -> handleQrCode(action.value)
                AddContactUiAction.CameraUnavailable -> markCameraUnavailable()
                is AddContactUiAction.TorchAvailabilityChanged -> updateTorchAvailability(action.available)
                else -> Unit
            }
        }

        private fun selectTab(tab: AddContactTab) {
            mutableUiState.value = mutableUiState.value.copy(selectedTab = tab)
        }

        private fun pasteInvite(value: String) {
            mutableUiState.value = mutableUiState.value.copy(selectedTab = AddContactTab.Paste)
            updateInviteText(value)
            mutableUiState.value = mutableUiState.value.copy(clipboardEmpty = value.isBlank())
        }

        private fun updateDisplayName(value: String) {
            mutableUiState.value =
                mutableUiState.value.copy(displayName = value.take(MAX_DISPLAY_NAME_LENGTH))
        }

        private fun updateCameraPermission(granted: Boolean) {
            mutableUiState.value =
                mutableUiState.value.copy(
                    cameraPermission = if (granted) CameraPermissionState.Granted else CameraPermissionState.Denied,
                    cameraFailure = null,
                )
        }

        private fun toggleTorch() {
            val current = mutableUiState.value
            if (current.torchAvailable) {
                mutableUiState.value = current.copy(torchEnabled = !current.torchEnabled)
            }
        }

        private fun handleQrCode(value: String) {
            mutableUiState.value = mutableUiState.value.copy(selectedTab = AddContactTab.Paste)
            updateInviteText(value)
        }

        private fun markCameraUnavailable() {
            mutableUiState.value = mutableUiState.value.copy(cameraFailure = CameraFailure.Unavailable)
        }

        private fun updateTorchAvailability(available: Boolean) {
            mutableUiState.value =
                mutableUiState.value.copy(
                    torchAvailable = available,
                    torchEnabled = mutableUiState.value.torchEnabled && available,
                )
        }

        private fun updateInviteText(value: String) {
            previewJob?.cancel()
            mutableUiState.value =
                mutableUiState.value.copy(
                    inviteText = value,
                    validation = if (value.isBlank()) InviteValidation.Idle else InviteValidation.Validating,
                    displayName = "",
                    isExistingContact = false,
                    importFailure = null,
                    clipboardEmpty = false,
                )
            if (value.isBlank()) return
            previewJob =
                viewModelScope.launch {
                    when (val result = parseContactInvite(value)) {
                        is ContactInvitePreviewResult.Available -> {
                            val currentState = mutableUiState.value
                            if (currentState.inviteText == value) {
                                mutableUiState.value =
                                    currentState.copy(
                                        validation = InviteValidation.Ready(result.preview),
                                        displayName = result.preview.displayName,
                                        isExistingContact = result.preview.isExistingContact,
                                    )
                            }
                        }

                        ContactInvitePreviewResult.InvalidInvite -> {
                            updateValidation(value, InviteValidation.InvalidInvite)
                        }

                        ContactInvitePreviewResult.SelfContact -> {
                            updateValidation(value, InviteValidation.SelfContact)
                        }

                        ContactInvitePreviewResult.AccountUnavailable -> {
                            updateValidation(value, InviteValidation.AccountUnavailable)
                        }

                        ContactInvitePreviewResult.PersistenceFailure -> {
                            updateValidation(value, InviteValidation.PersistenceFailure)
                        }
                    }
                }
        }

        private fun updateValidation(
            invite: String,
            validation: InviteValidation,
        ) {
            if (mutableUiState.value.inviteText == invite) {
                mutableUiState.value = mutableUiState.value.copy(validation = validation)
            }
        }

        private fun addContact() {
            val currentState = mutableUiState.value
            val preview = (currentState.validation as? InviteValidation.Ready)?.preview ?: return
            if (currentState.isImporting || currentState.importedContactId != null) return
            mutableUiState.value = currentState.copy(isImporting = true, importFailure = null)
            val displayNameOverride =
                currentState.displayName
                    .takeIf { it != preview.displayName }
            viewModelScope.launch {
                when (val result = importContactInvite(currentState.inviteText, displayNameOverride)) {
                    is ContactImportResult.Added -> {
                        completeImport(result.contactId, preview.mailboxId, displayNameOverride, false)
                    }

                    is ContactImportResult.Updated -> {
                        completeImport(result.contactId, preview.mailboxId, displayNameOverride, true)
                    }

                    else -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(isImporting = false, importFailure = AddContactError.ImportFailed)
                    }
                }
            }
        }

        private suspend fun completeImport(
            importedContactId: ContactId,
            mailboxId: MailboxId,
            displayName: String?,
            wasUpdated: Boolean,
        ) {
            val requestResult = acceptImportedMessageRequest(mailboxId, displayName)
            val acceptedContactId = (requestResult as? MessageRequestResult.Accepted)?.contactId
            val acceptanceFailure =
                when (requestResult) {
                    null, is MessageRequestResult.Accepted, MessageRequestResult.NotFound -> null
                    else -> AddContactError.ImportFailed
                }
            mutableUiState.value =
                mutableUiState.value.copy(
                    isImporting = false,
                    wasUpdated = wasUpdated,
                    importedContactId = acceptedContactId ?: importedContactId,
                    importFailure = acceptanceFailure,
                )
        }

        private fun startChat() {
            mutableUiState.value.importedContactId?.let { contactId ->
                viewModelScope.launch { eventChannel.send(AddContactUiEvent.OpenConversation(contactId)) }
            }
        }

        private fun navigateBack() {
            viewModelScope.launch { eventChannel.send(AddContactUiEvent.NavigateBack) }
        }

        private companion object {
            const val MAX_DISPLAY_NAME_LENGTH = 32
        }
    }
