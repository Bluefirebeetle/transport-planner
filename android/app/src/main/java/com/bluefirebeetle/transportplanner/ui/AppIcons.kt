package com.bluefirebeetle.transportplanner.ui

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector

/** Simple 24 dp icons drawn for this app (Material style, filled). */
object AppIcons {
    /** A packing case with a strap: Cargo. */
    val Cargo: ImageVector = materialIcon(name = "TP.Cargo") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(3f, 7f); lineTo(12f, 3f); lineTo(21f, 7f); lineTo(21f, 17f); lineTo(12f, 21f); lineTo(3f, 17f); close()
            // inner faces cut out to read as a box
            moveTo(5f, 8.6f); lineTo(11f, 11.3f); lineTo(11f, 18.4f); lineTo(5f, 15.7f); close()
            moveTo(13f, 11.3f); lineTo(19f, 8.6f); lineTo(19f, 15.7f); lineTo(13f, 18.4f); close()
            moveTo(6.4f, 7.1f); lineTo(12f, 4.7f); lineTo(17.6f, 7.1f); lineTo(12f, 9.6f); close()
        }
    }

    /** A flatbed truck: Vehicles. */
    val Truck: ImageVector = materialIcon(name = "TP.Truck") {
        materialPath {
            // load bed
            moveTo(1f, 6f); lineTo(14f, 6f); lineTo(14f, 15f); lineTo(1f, 15f); close()
            // cab
            moveTo(15f, 9f); lineTo(19.5f, 9f); lineTo(23f, 12.5f); lineTo(23f, 15f); lineTo(15f, 15f); close()
            // wheels
            moveTo(3.5f, 18f); arcToRelative(2f, 2f, 0f, true, true, 4f, 0f); arcToRelative(2f, 2f, 0f, true, true, -4f, 0f); close()
            moveTo(16.5f, 18f); arcToRelative(2f, 2f, 0f, true, true, 4f, 0f); arcToRelative(2f, 2f, 0f, true, true, -4f, 0f); close()
        }
    }

    /** A load sheet: Plan. */
    val Plan: ImageVector = materialIcon(name = "TP.Plan") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(7f, 6f); lineTo(17f, 6f); lineTo(17f, 11f); lineTo(7f, 11f); close()
            moveTo(7f, 13f); lineTo(17f, 13f); lineTo(17f, 14.6f); lineTo(7f, 14.6f); close()
            moveTo(7f, 16.4f); lineTo(13f, 16.4f); lineTo(13f, 18f); lineTo(7f, 18f); close()
        }
    }

    /** 3D cube outline. */
    val Cube3D: ImageVector = materialIcon(name = "TP.Cube") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(12f, 2f); lineTo(21f, 7f); lineTo(21f, 17f); lineTo(12f, 22f); lineTo(3f, 17f); lineTo(3f, 7f); close()
            moveTo(5f, 8.7f); lineTo(11f, 12f); lineTo(11f, 19.3f); lineTo(5f, 16f); close()
            moveTo(13f, 12f); lineTo(19f, 8.7f); lineTo(19f, 16f); lineTo(13f, 19.3f); close()
            moveTo(6.1f, 7f); lineTo(12f, 3.8f); lineTo(17.9f, 7f); lineTo(12f, 10.3f); close()
        }
    }

    /** Question mark in a circle: Help. */
    val Help: ImageVector = materialIcon(name = "TP.Help") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(12f, 2f); arcToRelative(10f, 10f, 0f, true, true, 0f, 20f); arcToRelative(10f, 10f, 0f, true, true, 0f, -20f); close()
            moveTo(11f, 16f); lineTo(13f, 16f); lineTo(13f, 18f); lineTo(11f, 18f); close()
            moveTo(12f, 6f)
            curveTo(9.8f, 6f, 8f, 7.8f, 8f, 10f); lineTo(10f, 10f)
            curveTo(10f, 8.9f, 10.9f, 8f, 12f, 8f); curveTo(13.1f, 8f, 14f, 8.9f, 14f, 10f)
            curveTo(14f, 12f, 11f, 11.75f, 11f, 15f); lineTo(13f, 15f)
            curveTo(13f, 12.75f, 16f, 12.5f, 16f, 10f); curveTo(16f, 7.8f, 14.2f, 6f, 12f, 6f); close()
        }
    }

    /** Document with an arrow: PDF / print. */
    val Pdf: ImageVector = materialIcon(name = "TP.Pdf") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(6f, 2f); lineTo(14f, 2f); lineTo(20f, 8f); lineTo(20f, 22f); lineTo(6f, 22f); close()
            moveTo(8f, 10f); lineTo(18f, 10f); lineTo(18f, 20f); lineTo(8f, 20f); close()
        }
        materialPath {
            moveTo(12f, 11.5f); lineTo(14f, 11.5f); lineTo(14f, 15f); lineTo(16f, 15f); lineTo(13f, 18.5f); lineTo(10f, 15f); lineTo(12f, 15f); close()
        }
    }

    /** Two overlapping sheets: Copy. */
    val Copy: ImageVector = materialIcon(name = "TP.Copy") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(8f, 6f); lineTo(20f, 6f); lineTo(20f, 22f); lineTo(8f, 22f); close()
            moveTo(10f, 8f); lineTo(18f, 8f); lineTo(18f, 20f); lineTo(10f, 20f); close()
        }
        materialPath {
            moveTo(4f, 2f); lineTo(16f, 2f); lineTo(16f, 4f); lineTo(6f, 4f); lineTo(6f, 18f); lineTo(4f, 18f); close()
        }
    }

    /** A folder: saved jobs. */
    val Folder: ImageVector = materialIcon(name = "TP.Folder") {
        materialPath {
            moveTo(2f, 5f); lineTo(9f, 5f); lineTo(11f, 7f); lineTo(22f, 7f); lineTo(22f, 19f); lineTo(2f, 19f); close()
        }
    }

    /** A picture (mountains in a frame). */
    val Picture: ImageVector = materialIcon(name = "TP.Picture") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(3f, 4f); lineTo(21f, 4f); lineTo(21f, 20f); lineTo(3f, 20f); close()
            moveTo(5f, 6f); lineTo(19f, 6f); lineTo(19f, 18f); lineTo(5f, 18f); close()
        }
        materialPath {
            moveTo(6f, 17f); lineTo(10f, 11f); lineTo(13f, 15f); lineTo(15f, 12.5f); lineTo(18f, 17f); close()
            moveTo(14.5f, 9f); arcToRelative(1.5f, 1.5f, 0f, true, true, 3f, 0f); arcToRelative(1.5f, 1.5f, 0f, true, true, -3f, 0f); close()
        }
    }

    /** A camera. */
    val Camera: ImageVector = materialIcon(name = "TP.Camera") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(2f, 7f); lineTo(7f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(17f, 7f); lineTo(22f, 7f); lineTo(22f, 20f); lineTo(2f, 20f); close()
            moveTo(8f, 13f); arcToRelative(4f, 4f, 0f, true, true, 8f, 0f); arcToRelative(4f, 4f, 0f, true, true, -8f, 0f); close()
        }
    }

    /** Clipboard: paste. */
    val Paste: ImageVector = materialIcon(name = "TP.Paste") {
        materialPath(pathFillType = PathFillType.EvenOdd) {
            moveTo(5f, 4f); lineTo(9f, 4f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 4f); lineTo(19f, 4f); lineTo(19f, 22f); lineTo(5f, 22f); close()
            moveTo(7f, 7f); lineTo(17f, 7f); lineTo(17f, 20f); lineTo(7f, 20f); close()
        }
    }
}
