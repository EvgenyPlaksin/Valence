package com.lnight.valence.features.conversation.impl.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.uitheme.components.ValenceSnackbarHost
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.AddContactNavigator
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.AttachmentPickerOption
import com.lnight.valence.features.conversation.impl.presentation.ConversationSnackbar
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiEvent
import com.lnight.valence.features.conversation.impl.presentation.ConversationViewModel
import kotlinx.coroutines.flow.collect
import java.io.File
import java.io.IOException

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
fun ConversationRoute(
    contactId: ContactId,
    viewModel: ConversationViewModel,
    addContactNavigator: AddContactNavigator,
    onBack: () -> Unit,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(contactId) {
        viewModel.onAction(ConversationUiAction.Load(contactId))
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.onAction(ConversationUiAction.CancelVoiceMemoRecording)
            viewModel.onAction(ConversationUiAction.ReleaseVoiceMemoPlayer)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val attachmentOpenFailedMessage = stringResource(R.string.conversation_attachment_open_failed)
    val galleryPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            uri?.let { viewModel.onAction(ConversationUiAction.AttachmentSourceSelected(it.toString())) }
        }
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { viewModel.onAction(ConversationUiAction.AttachmentSourceSelected(it.toString())) }
        }
    val cameraUri = remember { androidx.compose.runtime.mutableStateOf<Uri?>(null) }
    val cameraFile = remember { androidx.compose.runtime.mutableStateOf<File?>(null) }
    val cameraCapture =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
            val uri = cameraUri.value
            val file = cameraFile.value
            if (captured && uri != null) {
                viewModel.onAction(
                    ConversationUiAction.AttachmentSourceSelected(
                        uri = uri.toString(),
                        temporarySourcePath = cameraFile.value?.absolutePath,
                    ),
                )
            } else {
                file?.delete()
            }
            cameraUri.value = null
            cameraFile.value = null
        }
    val microphonePermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onAction(ConversationUiAction.VoiceMemoPermissionChanged(granted))
        }
    LaunchedEffect(viewModel, addContactNavigator, onBack) {
        viewModel.events.collect { event ->
            when (event) {
                ConversationUiEvent.NavigateBack -> {
                    onBack()
                }

                ConversationUiEvent.OpenAddContactInPaste -> {
                    addContactNavigator.navigateTo(
                        AddContactDestination(initialTab = AddContactTab.Paste),
                    )
                }

                is ConversationUiEvent.LaunchAttachmentPicker -> {
                    when (event.option) {
                        AttachmentPickerOption.Gallery -> {
                            galleryPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }

                        AttachmentPickerOption.File -> {
                            filePicker.launch(arrayOf("*/*"))
                        }

                        AttachmentPickerOption.Camera -> {
                            try {
                                val directory = File(context.cacheDir, CAMERA_DIRECTORY)
                                if (!directory.mkdirs() && !directory.isDirectory) {
                                    throw IOException("Camera staging directory is unavailable")
                                }
                                val file = File.createTempFile(CAMERA_PREFIX, CAMERA_SUFFIX, directory)
                                val uri =
                                    FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.files",
                                        file,
                                    )
                                cameraFile.value = file
                                cameraUri.value = uri
                                cameraCapture.launch(uri)
                            } catch (_: IOException) {
                                viewModel.onAction(ConversationUiAction.AttachmentSourceFailed)
                            } catch (_: IllegalArgumentException) {
                                viewModel.onAction(ConversationUiAction.AttachmentSourceFailed)
                            }
                        }
                    }
                }

                ConversationUiEvent.RequestVoiceMemoPermission -> {
                    microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                }

                is ConversationUiEvent.OpenExternalAttachment -> {
                    try {
                        val uri = attachmentUri(context, event.localPath)
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, event.contentType)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        )
                    } catch (_: ActivityNotFoundException) {
                        snackbarHostState.showSnackbar(attachmentOpenFailedMessage)
                    } catch (_: IllegalArgumentException) {
                        viewModel.onAction(ConversationUiAction.AttachmentSourceFailed)
                    }
                }

                is ConversationUiEvent.ShareAttachment -> {
                    try {
                        val uri = attachmentUri(context, event.localPath)
                        val sendIntent =
                            Intent(Intent.ACTION_SEND)
                                .setType(event.contentType)
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(sendIntent, null))
                    } catch (_: ActivityNotFoundException) {
                        snackbarHostState.showSnackbar(attachmentOpenFailedMessage)
                    } catch (_: IllegalArgumentException) {
                        viewModel.onAction(ConversationUiAction.AttachmentSourceFailed)
                    }
                }

                is ConversationUiEvent.ShowSnackbar -> {
                    val message =
                        when (event.message) {
                            ConversationSnackbar.MessageQueued -> {
                                R.string.conversation_message_queued
                            }

                            ConversationSnackbar.MessageRetryQueued -> {
                                R.string.conversation_retry_queued
                            }

                            ConversationSnackbar.MessageRetryFailed -> {
                                R.string.conversation_retry_failed
                            }

                            ConversationSnackbar.AttachmentPickerDeferred -> {
                                R.string.conversation_attachment_deferred
                            }

                            ConversationSnackbar.TrustVerified -> {
                                R.string.conversation_trust_verified
                            }

                            ConversationSnackbar.TrustAccepted -> {
                                R.string.conversation_trust_accepted
                            }

                            ConversationSnackbar.TrustUpdateFailed -> {
                                R.string.conversation_trust_update_failed
                            }

                            ConversationSnackbar.MessageCopied -> {
                                R.string.conversation_message_copied
                            }

                            ConversationSnackbar.MessageDeleted -> {
                                R.string.conversation_message_deleted
                            }

                            ConversationSnackbar.MessageDeleteFailed -> {
                                R.string.conversation_message_delete_failed
                            }

                            ConversationSnackbar.OriginalMessageNotFound -> {
                                R.string.conversation_original_not_found
                            }

                            ConversationSnackbar.VoiceMemoTooShort -> {
                                R.string.conversation_voice_memo_too_short
                            }

                            ConversationSnackbar.AttachmentFailed -> {
                                R.string.conversation_attachment_failed
                            }

                            ConversationSnackbar.VoiceMemoPermissionDenied -> {
                                R.string.conversation_voice_memo_permission_denied
                            }
                        }
                    snackbarHostState.showSnackbar(context.resources.getString(message))
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ConversationScreen(state.value, viewModel::onAction)
        ValenceSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

private const val CAMERA_DIRECTORY = "attachment-capture"
private const val CAMERA_PREFIX = "capture-"
private const val CAMERA_SUFFIX = ".jpg"

private fun attachmentUri(
    context: android.content.Context,
    path: String,
): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))
