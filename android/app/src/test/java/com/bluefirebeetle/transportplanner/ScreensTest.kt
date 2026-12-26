package com.bluefirebeetle.transportplanner

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.bluefirebeetle.transportplanner.data.CONTAINER_PRESETS
import com.bluefirebeetle.transportplanner.data.EXAMPLE_CARGO
import com.bluefirebeetle.transportplanner.data.JobInfo
import com.bluefirebeetle.transportplanner.ui.Platform
import com.bluefirebeetle.transportplanner.ui.TransportApp
import com.bluefirebeetle.transportplanner.ui.TransportTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders each screen to an image (build/screens) so the design can be checked without a phone. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreensTest {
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
        override fun useText(text: String) {}
    }

    private fun show(state: AppState) {
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        rule.setContent { TransportTheme(dark = false) { TransportApp(state, platform, SnackbarHostState()) } }
        settle()
    }

    private fun settle() {
        repeat(6) { rule.mainClock.advanceTimeBy(400); Thread.sleep(150); rule.waitForIdle() }
    }

    private fun example(page: Int) = AppState(null).apply {
        cargo = EXAMPLE_CARGO; job = JobInfo(name = "Example job"); guideSeen = true; this.page = page
    }

    private fun shot(name: String) = captureScreenRoboImage("build/screens/$name.png")

    @Test fun s01_guide() { show(AppState(null)); shot("01_guide") }

    @Test fun s02_cargo_empty() { show(AppState(null).apply { guideSeen = true }); shot("02_cargo_empty") }

    @Test fun s03_cargo_list() { show(example(0)); shot("03_cargo_list") }

    @Test fun s04_item_editor() {
        show(example(0))
        rule.onNodeWithText("Steel plate, 3.2 m wide").performClick(); settle()
        shot("04_item_editor")
    }

    @Test fun s05_vehicles() {
        show(example(1).apply { vehicles = vehicles.mapIndexed { i, v -> v.copy(cost = listOf(150.0, 300.0, 1200.0, 1800.0)[i]) } + CONTAINER_PRESETS[2].toVehicle() })
        shot("05_vehicles")
    }

    @Test fun s06_plan_top() { show(example(2)); shot("06_plan_top") }

    @Test fun s07_plan_summary() {
        show(example(2).apply { vehicles = vehicles.mapIndexed { i, v -> v.copy(cost = listOf(150.0, 300.0, 1200.0, 1800.0)[i]) } })
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Print or save PDF")); settle()
        shot("07_plan_summary")
    }

    @Test fun s08_view3d() {
        show(example(2))
        rule.onAllNodesWithText("3D")[1].performClick(); settle()
        shot("08_view3d")
    }

    @Test fun s10_pdf() {
        val state = example(2).apply {
            vehicles = vehicles.mapIndexed { i, v -> v.copy(cost = listOf(150.0, 300.0, 1200.0, 1800.0)[i]) }
            brandName = "Bluefire Logistics"
        }
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        java.io.File("build/screens").mkdirs()
        PdfExport.renderImages(state).forEachIndexed { i, b ->
            java.io.File("build/screens/pdf_page_${i + 1}.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun s11_view3d_pickup_dark() {
        val state = AppState(null).apply {
            cargo = listOf(
                com.bluefirebeetle.transportplanner.data.CargoItem("New item", 1.0, 120.0, 100.0, 100.0, 500.0),
                com.bluefirebeetle.transportplanner.data.CargoItem("New item", 1.0, 120.0, 100.0, 100.0, 500.0),
                com.bluefirebeetle.transportplanner.data.CargoItem("New item", 1.0, 120.0, 100.0, 100.0, 500.0),
            )
            guideSeen = true; page = 2
        }
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        rule.setContent { TransportTheme(dark = true) { TransportApp(state, platform, SnackbarHostState()) } }
        settle()
        rule.onAllNodesWithText("3D")[0].performClick(); settle()
        shot("11_view3d_pickup_dark")
    }

    @Test fun s09_cargo_dark() {
        val state = example(0)
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        rule.setContent { TransportTheme(dark = true) { TransportApp(state, platform, SnackbarHostState()) } }
        settle(); shot("09_cargo_dark")
    }

    @Test fun s12_import_sources() {
        show(AppState(null).apply { guideSeen = true; showImport = true })
        shot("12_import_sources")
    }

    @Test fun s13_import_review() {
        val text = "Packing list\n\nS.No\tDescription\tQty\tL x W x H (mm)\tGross Wt (kg)\tStackable\n" +
            "1\tGearbox crate\t2\t2400x1500x1600\t3200\tNo\n" +
            "2\tSpare parts case\t6\t1200x800x900\t410\tYes\n" +
            "3\tControl panel\t1\t2000x800x\t650\tNo\n" +
            "\tTotal\t9\t\t9,510\t\n"
        val state = AppState(null).apply {
            guideSeen = true; showImport = true
            importSession = ImportSession(com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(text), "text")
        }
        show(state)
        shot("13_import_review")
        rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasText("Use a different source")); settle()
        shot("14_import_review_rows")
    }

    @Test fun s15_banner_layout() {
        val state = AppState(null).apply { cargo = com.bluefirebeetle.transportplanner.data.EXAMPLE_CARGO; guideSeen = true; adsReady = true }
        state.plan = computePlan(state.cargo, state.vehicles, state.centre, state.rankCost)
        rule.setContent {
            com.bluefirebeetle.transportplanner.ui.TransportTheme {
                com.bluefirebeetle.transportplanner.ui.TransportApp(state, platform, androidx.compose.material3.SnackbarHostState(), banner = {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxWidth().height(50.dp)
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { androidx.compose.material3.Text("Test ad banner 320 × 50") }
                })
            }
        }
        settle()
        shot("15_banner_layout")
    }

    @Test fun s16_import_plain_paste() {
        val text = "120\t100\t90\t4\t500\n240\t150\t160\t2\t1200\n80\t60\t50\t10\t45\n"
        val state = AppState(null).apply {
            guideSeen = true; showImport = true
            importSession = ImportSession(com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(text), "text")
        }
        show(state)
        shot("16_import_plain_paste")
    }

    @Test fun s17_import_start() {
        show(AppState(null).apply { guideSeen = true; showImport = true })
        shot("17_import_start")
    }

    @Test fun s18_import_chosen_format() {
        val text = "Crate\t4\t120\t100\t90\t500\nPallet\t2\t240\t150\t160\t1200\n"
        val state = AppState(null).apply {
            guideSeen = true; showImport = true; importFormat = InputFormat.DQLWHW
            importSession = ImportSession(com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(text), "text", InputFormat.DQLWHW)
        }
        show(state)
        shot("18_import_chosen_format")
    }
}
