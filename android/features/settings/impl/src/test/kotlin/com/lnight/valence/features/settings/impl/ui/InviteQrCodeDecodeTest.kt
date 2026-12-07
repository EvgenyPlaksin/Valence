package com.lnight.valence.features.settings.impl.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.settings.impl.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class InviteQrCodeDecodeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun inviteQrDecodesAfterCenterLogoAndFinderEyeStyling() {
        val invite = "valence://invite/v1?mailbox=sample&delivery=sample"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.setContent {
            ValenceTheme {
                InviteQrCode(invite, Modifier.size(252.dp))
            }
        }

        val bitmap =
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.settings_invite_qr_description))
                .captureToImage()
                .asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val decoded =
            QRCodeReader().decode(
                BinaryBitmap(
                    HybridBinarizer(
                        RGBLuminanceSource(bitmap.width, bitmap.height, pixels),
                    ),
                ),
            )

        assertEquals(invite, decoded.text)
    }
}
