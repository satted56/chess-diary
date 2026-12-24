package com.chessdiary.app.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A selectable board style: either the built-in classic colours or a bundled texture. */
data class BoardSkin(
    val id: String,
    val name: String,
    val assetPath: String?,
    val light: Color,
    val dark: Color,
)

object BoardSkins {
    val classic = BoardSkin(
        id = "classic",
        name = "Classic",
        assetPath = null,
        light = BoardLight,
        dark = BoardDark,
    )

    val paper = BoardSkin(
        id = "paper",
        name = "Vintage Paper",
        assetPath = "boards/paper.webp",
        light = Color(0xFFF3E6CA),
        dark = Color(0xFF2B2C25),
    )

    val antique = BoardSkin(
        id = "antique",
        name = "Antique",
        assetPath = "boards/antique.webp",
        light = Color(0xFFE6D6B7),
        dark = Color(0xFF201D13),
    )

    val sage = BoardSkin(
        id = "sage",
        name = "Sage",
        assetPath = "boards/sage.webp",
        light = Color(0xFFDEE7CB),
        dark = Color(0xFF92A298),
    )

    val forest = BoardSkin(
        id = "forest",
        name = "Forest",
        assetPath = "boards/forest.webp",
        light = Color(0xFFEEEED3),
        dark = Color(0xFF769556),
    )

    val ocean = BoardSkin(
        id = "ocean",
        name = "Ocean",
        assetPath = "boards/ocean.webp",
        light = Color(0xFFFBF1E9),
        dark = Color(0xFF468CA7),
    )

    val all: List<BoardSkin> = listOf(classic, paper, antique, sage, forest, ocean)

    fun byId(id: String?): BoardSkin = all.firstOrNull { it.id == id } ?: classic
}

val LocalBoardSkin = staticCompositionLocalOf { BoardSkins.classic }

private val boardBitmapCache = mutableMapOf<String, ImageBitmap>()

@Composable
fun rememberBoardSkinBitmap(skin: BoardSkin): ImageBitmap? {
    val context = LocalContext.current
    val path = skin.assetPath
    val state = produceState<ImageBitmap?>(
        initialValue = path?.let { boardBitmapCache[it] },
        key1 = path,
    ) {
        if (path == null) {
            value = null
            return@produceState
        }
        val cached = boardBitmapCache[path]
        if (cached != null) {
            value = cached
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(path).use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()?.also { boardBitmapCache[path] = it }
        }
    }
    return state.value
}
