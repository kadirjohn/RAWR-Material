package com.rawr.camera.ui.icons.rounded

import androidx.compose.ui.graphics.vector.ImageVector
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.materialIcon
import com.rawr.camera.ui.icons.materialPath

public val Icons.Rounded.Tonality: ImageVector
    get() {
        if (_tonality != null) return _tonality!!
        _tonality = materialIcon(name = "Rounded.Tonality") {
            materialPath {
                moveTo(12.0f, 2.0f)
                curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                close()
                moveTo(11.0f, 19.93f)
                curveTo(7.05f, 19.44f, 4.0f, 16.08f, 4.0f, 12.0f)
                reflectiveCurveToRelative(3.05f, -7.44f, 7.0f, -7.93f)
                verticalLineToRelative(15.86f)
                close()
                moveTo(13.0f, 4.07f)
                curveToRelative(1.03f, 0.13f, 2.0f, 0.45f, 2.87f, 0.93f)
                horizontalLineTo(13.0f)
                verticalLineTo(4.07f)
                close()
                moveTo(13.0f, 7.0f)
                horizontalLineToRelative(4.24f)
                curveToRelative(0.25f, 0.31f, 0.48f, 0.65f, 0.68f, 1.0f)
                horizontalLineTo(13.0f)
                verticalLineTo(7.0f)
                close()
                moveTo(13.0f, 10.0f)
                horizontalLineToRelative(6.74f)
                curveToRelative(0.08f, 0.33f, 0.15f, 0.66f, 0.19f, 1.0f)
                horizontalLineTo(13.0f)
                verticalLineTo(10.0f)
                close()
                moveTo(13.0f, 13.0f)
                horizontalLineToRelative(6.93f)
                curveToRelative(-0.04f, 0.34f, -0.11f, 0.67f, -0.19f, 1.0f)
                horizontalLineTo(13.0f)
                verticalLineTo(13.0f)
                close()
                moveTo(13.0f, 16.0f)
                horizontalLineToRelative(4.92f)
                curveToRelative(-0.2f, 0.35f, -0.43f, 0.69f, -0.68f, 1.0f)
                horizontalLineTo(13.0f)
                verticalLineTo(16.0f)
                close()
                moveTo(13.0f, 19.93f)
                verticalLineTo(19.0f)
                horizontalLineToRelative(2.87f)
                curveToRelative(-0.87f, 0.48f, -1.84f, 0.8f, -2.87f, 0.93f)
                close()
            }
        }
        return _tonality!!
    }

private var _tonality: ImageVector? = null
