package io.github.gxl946.homeshare

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun builder(name: String): ImageVector.Builder = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
)

private fun ImageVector.Builder.fillPath(pathData: String): ImageVector.Builder =
    addPath(
        pathData = PathParser().parsePathString(pathData).toNodes(),
        fill = SolidColor(Color.Black),
    )

val PreviewHomeIcon: ImageVector by lazy {
    builder("PreviewHome")
        .fillPath("M12 3.2 3.4 10a1 1 0 0 0 .6 1.8H5v7.4c0 .8.6 1.4 1.4 1.4h3.4v-5.1c0-.6.5-1.1 1.1-1.1h2.2c.6 0 1.1.5 1.1 1.1v5.1h3.4c.8 0 1.4-.6 1.4-1.4v-7.4h1a1 1 0 0 0 .6-1.8L12 3.2Z")
        .build()
}

val PreviewAboutIcon: ImageVector by lazy {
    builder("PreviewAbout")
        .fillPath("M12 2.6a9.4 9.4 0 1 0 0 18.8 9.4 9.4 0 0 0 0-18.8Zm0 4.5a1.25 1.25 0 1 1 0 2.5 1.25 1.25 0 0 1 0-2.5Zm-1.2 4.1h2.4v6.1h-2.4v-6.1Z")
        .build()
}

val RefreshIcon: ImageVector by lazy {
    builder("Refresh")
        .fillPath("M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z")
        .build()
}