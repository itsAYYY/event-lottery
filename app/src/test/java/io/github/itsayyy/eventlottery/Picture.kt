package io.github.itsayyy.eventlottery

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import java.io.File

/**
 * Draws this part of the screen into a picture.
 *
 * Compose's own captureToImage waits for a real screen to redraw, which never happens in tests that
 * run without a phone.
 */
fun SemanticsNodeInteraction.picture(): Bitmap {
    val node = fetchSemanticsNode()
    val view = (node.root as ViewRootForTest).view
    val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(screen))
    val bounds = node.boundsInRoot
    return Bitmap.createBitmap(
        screen,
        bounds.left.toInt(),
        bounds.top.toInt(),
        bounds.width.toInt(),
        bounds.height.toInt(),
    )
}

/** Saves this part of the screen as app/build/screenshots/[name].png, to look at after each run. */
fun SemanticsNodeInteraction.saveScreenshot(name: String) = picture().saveAs(name)

/** Saves the whole screen, with sheets on top. Those are in a window of their own, so [saveScreenshot] misses them. */
fun ComposeContentTestRule.saveAllWindows(name: String) {
    val windows = onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view }
    val screen = Bitmap.createBitmap(windows.first().width, windows.first().height, Bitmap.Config.ARGB_8888)
    windows.forEach { it.draw(Canvas(screen)) }
    screen.saveAs(name)
}

private fun Bitmap.saveAs(name: String) {
    val file = File("build/screenshots/$name.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
}
