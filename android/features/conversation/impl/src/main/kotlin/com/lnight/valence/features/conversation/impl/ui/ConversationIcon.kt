package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.lnight.valence.core.uitheme.R as ThemeR

internal enum class ConversationIcon(
    val resource: Int,
) {
    Add(ThemeR.drawable.ic_symbol_add),
    ArrowBack(ThemeR.drawable.ic_symbol_arrow_back),
    Block(ThemeR.drawable.ic_symbol_block),
    Camera(ThemeR.drawable.ic_symbol_photo_camera),
    Chat(ThemeR.drawable.ic_symbol_chat),
    ChevronRight(ThemeR.drawable.ic_symbol_chevron_right),
    Close(ThemeR.drawable.ic_symbol_close),
    ContentCopy(ThemeR.drawable.ic_symbol_content_copy),
    Delete(ThemeR.drawable.ic_symbol_delete),
    Done(ThemeR.drawable.ic_symbol_done),
    DoneAll(ThemeR.drawable.ic_symbol_done_all),
    Error(ThemeR.drawable.ic_symbol_error),
    Edit(ThemeR.drawable.ic_symbol_edit),
    Extension(ThemeR.drawable.ic_symbol_extension),
    File(ThemeR.drawable.ic_symbol_description),
    Gallery(ThemeR.drawable.ic_symbol_photo_library),
    GppBad(ThemeR.drawable.ic_symbol_gpp_bad),
    GppMaybe(ThemeR.drawable.ic_symbol_gpp_maybe),
    FlashlightOff(ThemeR.drawable.ic_symbol_flashlight_off),
    FlashlightOn(ThemeR.drawable.ic_symbol_flashlight_on),
    HighDefinition(ThemeR.drawable.ic_symbol_hd),
    KeyOff(ThemeR.drawable.ic_symbol_key_off),
    Link(ThemeR.drawable.ic_symbol_link),
    Lock(ThemeR.drawable.ic_symbol_lock),
    LockOpen(com.lnight.valence.features.conversation.impl.R.drawable.ic_symbol_lock_open),
    Mic(ThemeR.drawable.ic_symbol_mic),
    More(ThemeR.drawable.ic_symbol_more_vert),
    NotificationsActive(ThemeR.drawable.ic_symbol_notifications_active),
    NotificationsOff(ThemeR.drawable.ic_symbol_notifications_off),
    PersonAdd(ThemeR.drawable.ic_symbol_person_add),
    QrCode2(ThemeR.drawable.ic_symbol_qr_code_scanner),
    Refresh(ThemeR.drawable.ic_symbol_refresh),
    Reply(ThemeR.drawable.ic_symbol_reply),
    Send(ThemeR.drawable.ic_symbol_send),
    Play(ThemeR.drawable.ic_symbol_play_arrow),
    Pause(ThemeR.drawable.ic_symbol_pause),
    OpenInNew(ThemeR.drawable.ic_symbol_open_in_new),
    Share(ThemeR.drawable.ic_symbol_share),
    Schedule(ThemeR.drawable.ic_symbol_schedule),
    TrustVerified(ThemeR.drawable.ic_symbol_verified_user),
    VerifiedCheck(ThemeR.drawable.ic_symbol_check_circle),
    Star(ThemeR.drawable.ic_symbol_star),
    Warning(ThemeR.drawable.ic_symbol_warning),
}

@Composable
internal fun ConversationIcon(
    icon: ConversationIcon,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(icon.resource),
        contentDescription = null,
        modifier = modifier,
        tint = tint,
    )
}
