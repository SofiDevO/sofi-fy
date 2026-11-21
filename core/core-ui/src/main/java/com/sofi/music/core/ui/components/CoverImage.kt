package com.sofi.music.core.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState

/**
 * Album artwork loaded with Coil; on success it can feed the dynamic accent.
 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Int = 16,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(url)
            .build(),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}

/**
 * Sets the app accent from artwork while a screen is visible.
 * Symfonium-style: the album/artist page derives colors from its own cover.
 */
@Composable
fun RememberArtworkAccent(
    artworkUrl: String?,
    extractor: ArtworkColorExtractor,
    accentState: DynamicAccentState,
) {
    LaunchedEffect(artworkUrl) {
        if (artworkUrl != null) {
            val color = extractor.extract(artworkUrl)
            accentState.set(color)
        } else {
            accentState.reset()
        }
    }
}
