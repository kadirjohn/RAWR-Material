package com.rawr.camera.ui.icons.rounded

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.materialIcon
import com.rawr.camera.ui.icons.materialPath

internal val Icons.Rounded.Lock: ImageVector
    get() = LockIcon

private val LockIcon = materialIcon("Rounded.Lock") {
    materialPath(pathFillType = PathFillType.EvenOdd) {
        moveTo(7f, 10f)
        verticalLineTo(7f)
        curveTo(7f, 4.24f, 9.24f, 2f, 12f, 2f)
        curveTo(14.76f, 2f, 17f, 4.24f, 17f, 7f)
        verticalLineTo(10f)
        horizontalLineTo(18f)
        quadTo(20f, 10f, 20f, 12f)
        verticalLineTo(20f)
        quadTo(20f, 22f, 18f, 22f)
        horizontalLineTo(6f)
        quadTo(4f, 22f, 4f, 20f)
        verticalLineTo(12f)
        quadTo(4f, 10f, 6f, 10f)
        close()
        moveTo(9f, 10f)
        verticalLineTo(7f)
        curveTo(9f, 5.34f, 10.34f, 4f, 12f, 4f)
        curveTo(13.66f, 4f, 15f, 5.34f, 15f, 7f)
        verticalLineTo(10f)
        close()
        moveTo(10.5f, 15f)
        quadTo(10.5f, 13.5f, 12f, 13.5f)
        quadTo(13.5f, 13.5f, 13.5f, 15f)
        verticalLineTo(17.5f)
        quadTo(13.5f, 19f, 12f, 19f)
        quadTo(10.5f, 19f, 10.5f, 17.5f)
        close()
    }
}
