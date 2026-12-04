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
    Camera(ThemeR.drawable.ic_symbol_photo_camera),
    Close(ThemeR.drawable.ic_symbol_close),
    Done(ThemeR.drawable.ic_symbol_done),
    DoneAll(ThemeR.drawable.ic_symbol_done_all),
    Error(ThemeR.drawable.ic_symbol_error),
    Extension(ThemeR.drawable.ic_symbol_extension),
    File(ThemeR.drawable.ic_symbol_description),
    Gallery(ThemeR.drawable.ic_symbol_photo_library),
    GppBad(ThemeR.drawable.ic_symbol_gpp_bad),
    GppMaybe(ThemeR.drawable.ic_symbol_gpp_maybe),
    KeyOff(ThemeR.drawable.ic_symbol_key_off),
    Lock(ThemeR.drawable.ic_symbol_lock),
    More(ThemeR.drawable.ic_symbol_more_vert),
    PersonAdd(ThemeR.drawable.ic_symbol_person_add),
    Refresh(ThemeR.drawable.ic_symbol_refresh),
    Send(ThemeR.drawable.ic_symbol_send),
    Schedule(ThemeR.drawable.ic_symbol_schedule),
    TrustVerified(ThemeR.drawable.ic_symbol_verified_user),
    VerifiedCheck(ThemeR.drawable.ic_symbol_check_circle),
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
