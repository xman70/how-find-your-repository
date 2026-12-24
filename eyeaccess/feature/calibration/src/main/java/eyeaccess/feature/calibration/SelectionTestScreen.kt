package eyeaccess.feature.calibration

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.gaze.ValidationMetrics
import eyeaccess.core.engine.interaction.AdaptiveGrid
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.startHalf
import eyeaccess.core.ui.theme.targetHeight
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.random.Random

/** A grid of the selection test (TEST_PLAN TP-UX-01). */
private enum class TestGrid(val columns: Int, val rows: Int) { PHONE_3X6(3, 6), PHONE_2X4(2, 4), ADAPTIVE(0, 0) }

private data class SelectionOutcome(val correct: Int, val wrong: Int, val timeouts: Int, val medianSeconds: Double?)

private sealed interface TestStage {
    data object Menu : TestStage
    data class Running(val grid: TestGrid) : TestStage
    data class Result(val grid: TestGrid, val outcome: SelectionOutcome) : TestStage
    data object Reading : TestStage
    data class ReadingResult(val activations: Int) : TestStage
}

/**
 * The selection test of TEST_PLAN TP-UX-01, for the Phase 3 pilot (docs/PILOT_PROTOCOL.md):
 * 30 prompted targets on a 3 × 6, 2 × 4 or adaptive grid with the gaze cursor visible, then a
 * two-minute reading passage over unprompted targets to count false activations.
 *
 * Results are shown on screen for the experimenter to write down. Nothing is stored or sent.
 * Needs a pointer: an eye-gaze calibration, or head control ([headControl]). The adaptive grid is
 * sized from the calibration's recommended target size ([pitchCm]), so it is offered only with
 * eye gaze; with head control the 3 × 6 and 2 × 4 grids and the reading passage remain.
 */
@Composable
fun SelectionTestScreen(
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    headControl: Boolean = false,
) {
    var stage by remember { mutableStateOf<TestStage>(TestStage.Menu) }
    when (val current = stage) {
        TestStage.Menu -> EyeAccessScreen(title = stringResource(R.string.selection_title), modifier = modifier, onBack = onBack) {
            if (screen == null || (pitchCm == null && !headControl)) {
                Text(stringResource(R.string.selection_needs_calibration), style = MaterialTheme.typography.bodyLarge)
                return@EyeAccessScreen
            }
            Text(
                stringResource(if (headControl) R.string.selection_intro_head else R.string.selection_intro),
                style = MaterialTheme.typography.bodyLarge,
            )
            buildList {
                add(TestGrid.PHONE_3X6 to R.string.selection_grid_3x6)
                add(TestGrid.PHONE_2X4 to R.string.selection_grid_2x4)
                if (!headControl && pitchCm != null) add(TestGrid.ADAPTIVE to R.string.selection_grid_adaptive)
            }.forEach { (grid, label) ->
                DwellButton(onClick = { stage = TestStage.Running(grid) }, gazeId = "selection.${grid.name}", modifier = Modifier.fillMaxWidth()) {
                    ButtonLabel(stringResource(label))
                }
            }
            DwellButton(onClick = { stage = TestStage.Reading }, gazeId = "selection.reading", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.selection_reading))
            }
        }
        is TestStage.Running -> PromptedRun(current.grid, screen!!, pitchCm) { outcome -> stage = TestStage.Result(current.grid, outcome) }
        is TestStage.Result -> EyeAccessScreen(title = stringResource(R.string.selection_title), modifier = modifier, onBack = { stage = TestStage.Menu }) {
            val o = current.outcome
            val total = o.correct + o.wrong + o.timeouts
            Text(
                stringResource(R.string.selection_result, o.correct, total, 100.0 * o.correct / maxOf(1, total), o.wrong, o.timeouts) +
                    (o.medianSeconds?.let { " " + stringResource(R.string.selection_result_time, "%.1f".format(Locale.ROOT, it)) } ?: ""),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        TestStage.Reading -> ReadingRun(screen!!) { activations -> stage = TestStage.ReadingResult(activations) }
        is TestStage.ReadingResult -> EyeAccessScreen(title = stringResource(R.string.selection_title), modifier = modifier, onBack = { stage = TestStage.Menu }) {
            Text(stringResource(R.string.selection_reading_result, current.activations, current.activations / (READING_MILLIS / 60_000.0)), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private val GAP = 8.dp
private const val PROMPTS = 30
private const val PROMPT_TIMEOUT_MILLIS = 10_000L
private const val READING_MILLIS = 120_000L

/** Fixed pseudo-random prompt order without immediate repeats, the same for every participant. */
private fun promptOrder(cells: Int): List<Int> {
    val random = Random(SEED)
    val order = mutableListOf<Int>()
    while (order.size < PROMPTS) {
        val next = random.nextInt(cells)
        if (order.lastOrNull() != next) order += next
    }
    return order
}

private const val SEED = 20_261_209

@Composable
private fun PromptedRun(grid: TestGrid, screen: ScreenGeometry, pitchCm: Double?, onDone: (SelectionOutcome) -> Unit) {
    var area by remember { mutableStateOf(IntSize.Zero) }
    val size = remember(grid, area) {
        when {
            grid != TestGrid.ADAPTIVE -> grid.columns to grid.rows
            area == IntSize.Zero || pitchCm == null -> null
            else -> AdaptiveGrid.layout(area.width.toFloat(), area.height.toFloat(), screen.pixelsPerCm, pitchCm, maxColumns = 6, maxRows = 10)
                ?.let { it.columns to it.rows }
        }
    }
    var index by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    var timeouts by remember { mutableIntStateOf(0) }
    val times = remember { mutableStateListOf<Double>() }
    var shownAt by remember { mutableLongStateOf(System.nanoTime()) }
    val order = remember(size) { size?.let { promptOrder(it.first * it.second) } }

    fun advance() {
        if (index + 1 >= PROMPTS) {
            onDone(SelectionOutcome(correct, wrong, timeouts, ValidationMetrics.median(times.toList())))
        } else {
            index++
            shownAt = System.nanoTime()
        }
    }
    LaunchedEffect(index, order) {
        if (order == null) return@LaunchedEffect
        shownAt = System.nanoTime()
        delay(PROMPT_TIMEOUT_MILLIS)
        timeouts++
        advance()
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(GAP), verticalArrangement = Arrangement.spacedBy(GAP)) {
            // Beside the gaze pause button. The cells start below it: it would cover two of them.
            Text(
                stringResource(R.string.selection_progress, index + 1, PROMPTS),
                modifier = Modifier.startHalf().heightIn(min = targetHeight()),
                style = MaterialTheme.typography.titleMedium,
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { area = it }) {
                if (size != null && order != null) {
                    CellGrid(size.first, size.second, prompted = order[index]) { cell ->
                        if (cell == order[index]) {
                            correct++
                            times += (System.nanoTime() - shownAt) / 1e9
                        } else {
                            wrong++
                        }
                        advance()
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingRun(screen: ScreenGeometry, onDone: (Int) -> Unit) {
    var activations by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(READING_MILLIS)
        onDone(activations)
    }
    val columns = 3
    val rows = maxOf(4, (6.0 * screen.heightPx / screen.widthPx / 2.0).toInt())
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Below the gaze pause button, which would cover the beginning of the text.
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(start = GAP, end = GAP, top = targetHeight() + GAP * 2, bottom = GAP)) {
            CellGrid(columns, rows, prompted = null) { activations++ }
            Text(
                stringResource(R.string.selection_reading_text),
                modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)).padding(8.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Equal cells filling the space; [prompted] is highlighted. Every cell is a dwell target. */
@Composable
private fun CellGrid(columns: Int, rows: Int, prompted: Int?, onSelect: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(rows) { row ->
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(columns) { column ->
                    val cell = row * columns + column
                    DwellButton(
                        onClick = { onSelect(cell) },
                        gazeId = "selection.cell.$cell",
                        style = if (cell == prompted) DwellButtonStyle.Primary else DwellButtonStyle.Secondary,
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    ) {
                        if (cell == prompted) ButtonLabel(stringResource(R.string.selection_look_here))
                    }
                }
            }
        }
    }
}
