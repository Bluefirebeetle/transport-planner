package com.bluefirebeetle.transportplanner

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.bluefirebeetle.transportplanner.data.EXAMPLE_CARGO
import com.bluefirebeetle.transportplanner.data.JobInfo
import com.bluefirebeetle.transportplanner.engine.TableImport
import com.bluefirebeetle.transportplanner.ui.Platform
import com.bluefirebeetle.transportplanner.ui.TransportApp
import com.bluefirebeetle.transportplanner.ui.TransportTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Play Store screenshots: 1050 x 2100 px (exactly 1:2, within Play's limits). */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xxhdpi")
class StoreScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private val platform = object : Platform {
        override fun copyText(text: String) {}
        override fun shareText(text: String) {}
        override fun printPdf() {}
        override fun sharePdf() {}
        override fun exportJobs() {}
        override fun importJobs() {}
        override fun pickLogo() {}
        override fun pasteFromClipboard() {}
        override fun pickPicture() {}
        override fun takePhoto() {}
        override fun pickFile() {}
        override fun useText(text: String) {}
    }

    private fun show(state: AppState, dark: Boolean = false) {
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        rule.setContent { TransportTheme(dark = dark) { TransportApp(state, platform, SnackbarHostState()) } }
        settle()
    }

    private fun settle() {
        repeat(6) { rule.mainClock.advanceTimeBy(400); Thread.sleep(150); rule.waitForIdle() }
    }

    private fun example(page: Int) = AppState(null).apply {
        cargo = EXAMPLE_CARGO; job = JobInfo(name = "Site delivery, pump station"); guideSeen = true; this.page = page
        vehicles = vehicles.mapIndexed { i, v -> v.copy(cost = listOf(150.0, 300.0, 1200.0, 1800.0)[i]) }
    }

    private fun shot(name: String) = captureScreenRoboImage("build/screens/store/$name.png")

    @Test fun p1_cargo() { show(example(0)); shot("1_cargo") }

    @Test fun p2_import() {
        val text = "S.No\tDescription\tQty\tL x W x H (mm)\tGross Wt (kg)\tStackable\n" +
            "1\tGearbox crate\t2\t2400x1500x1600\t3200\tNo\n" +
            "2\tSpare parts case\t6\t1200x800x900\t410\tYes\n" +
            "3\tControl panel\t1\t2000x800x2100\t650\tNo\n" +
            "4\tPipe bundle\t3\t6000x600x500\t1450\tYes\n"
        show(AppState(null).apply {
            guideSeen = true; showImport = true
            importSession = ImportSession(TableImport.parseDelimited(text), "picture")
        })
        shot("2_import")
    }

    @Test fun p3_plan() {
        show(example(2))
        rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(hasText("Load 2")); settle()
        shot("3_plan")
    }

    @Test fun p4_view3d() {
        show(example(2))
        rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(hasText("Load 2")); settle()
        val n = rule.onAllNodesWithText("3D").fetchSemanticsNodes().size
        rule.onAllNodesWithText("3D")[n - 1].performClick(); settle()
        shot("4_view3d")
    }

    @Test fun p5_summary() {
        show(example(2))
        rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(hasText("Print or save PDF")); settle()
        shot("5_summary")
    }

    @Test fun p6_vehicles() { show(example(1)); shot("6_vehicles") }

    @Test fun p7_dark() { show(example(2), dark = true); shot("7_plan_dark") }
}
