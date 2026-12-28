package eyeaccess.feature.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.core.engine.browser.DisplayText
import eyeaccess.core.engine.browser.NavigationPolicy
import eyeaccess.core.engine.browser.ViewRect
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.StoredBookmarks
import eyeaccess.core.model.TextEntryRequester
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.FittedLabel
import eyeaccess.core.ui.components.NoticeCard
import eyeaccess.core.ui.components.isLowWindow
import eyeaccess.core.ui.components.page
import eyeaccess.core.ui.components.widthAtMost
import eyeaccess.core.ui.theme.LocalReducedMotion
import eyeaccess.core.ui.theme.targetHeight
import eyeaccess.feature.browser.R
import eyeaccess.feature.browser.session.BrowserNotice
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.BrowserTab
import eyeaccess.feature.browser.session.TabState
import eyeaccess.feature.browser.web.PageDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The gaze browser (ARCHITECTURE §11, PROJECT_PLAN Phase 5). Experimental: it has been tested
 * only on emulators, and says so on its start page.
 *
 * Everything on it is a large dwell target: the page itself is not, because page elements are
 * small and close together. Links and controls are chosen from a list of what is visible, either
 * all of it (Links) or one area of the page at a time (Area). Typed text comes from the gaze
 * keyboard through [textEntry], requested in [requestScope], which outlives this screen (ADR-027).
 *
 * @param session the open tabs, which outlive this screen (ADR-031).
 * @param safeBrowsing the user's Safe Browsing choice, off by default (ADR-032).
 * @param onClose leaves the browser; the tabs stay open until the app ends.
 * @param speech the optional speech output (ADR-041); null while speech is off. It adds a Speak
 *   button to the links list.
 */
@Composable
fun BrowserScreen(
    session: BrowserSession,
    bookmarks: BookmarkRepository,
    textEntry: TextEntryRequester,
    requestScope: CoroutineScope,
    safeBrowsing: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    speech: SpeechOutput? = null,
) {
    val activity = LocalActivity.current
    val resources = LocalResources.current
    val screenScope = rememberCoroutineScope()
    val controller = remember(session, bookmarks, textEntry, requestScope, screenScope, resources) {
        BrowserController(session, bookmarks, textEntry, requestScope, screenScope, resources)
    }
    val tabs by session.tabs.collectAsStateWithLifecycle()
    val currentId by session.currentId.collectAsStateWithLifecycle()
    val stored by bookmarks.bookmarks.collectAsStateWithLifecycle(StoredBookmarks())
    val tab = tabs.firstOrNull { it.id == currentId }
    val tabState = tab?.state?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(session, safeBrowsing) { session.setSafeBrowsing(safeBrowsing) }
    DisposableEffect(session, activity) {
        // WebViews are created with the activity while it is shown (ADR-031).
        session.useActivity(activity)
        session.currentTab?.onShown()
        onDispose {
            session.currentTab?.onHidden()
            session.useActivity(null)
        }
    }
    // An empty tab whenever none is open: at first, after the last tab closed or data was cleared.
    LaunchedEffect(session, tabs.isEmpty()) {
        if (tabs.isEmpty()) session.openTab()
    }
    LaunchedEffect(controller, tab, tabState?.generation) { controller.pageEnded() }
    BackHandler {
        if (!controller.back()) onClose()
    }

    // What covers the page, or stands in its place, can be taller than its space: a website's
    // question, a notice, a new tab's page. Up and Down move that first and only then the page,
    // because without a touch nothing else could. Whatever comes next starts at its beginning.
    val question = tabState?.dialog
    val cover: Any? = question ?: tabState?.notice ?: currentId.takeIf { tabState?.url == null }
    val coverScroll = remember(cover) { ScrollState(initial = 0) }
    val reducedMotion = LocalReducedMotion.current
    fun coverGoesOn(down: Boolean): Boolean =
        cover != null && if (down) coverScroll.canScrollForward else coverScroll.canScrollBackward
    // A page that waits for an answer to its question does not move.
    fun canScroll(down: Boolean): Boolean = coverGoesOn(down) || (tabState?.hasPage == true && question == null)
    fun scroll(down: Boolean) {
        if (coverGoesOn(down)) screenScope.launch { coverScroll.page(down, reducedMotion) } else controller.scroll(down)
    }

    val panel = controller.panel
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Both bars are always laid out and at most one is shown, so the page keeps its size
            // when Area selection starts or a panel covers it. Otherwise the page would grow
            // under the list, and content fixed to the bottom of a page (a cookie banner, a
            // tab bar) would move out of the area the user chose. The hidden bar is measured but
            // never placed, so it is not drawn and takes no touches: an earlier version kept it
            // on top, transparent, and it swallowed every tap on the toolbar (TP-INST-09).
            val toolbarShown = panel == BrowserPanel.None && !controller.areaMode
            val areaBarShown = panel == BrowserPanel.None && controller.areaMode
            PageWithButtons(
                page = { PageArea(controller, tab, tabState, stored, safeBrowsing, coverScroll, panelOpen = panel != BrowserPanel.None) },
                shownButtons = when {
                    toolbarShown -> 0
                    areaBarShown -> 1
                    else -> null
                },
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            ) { beside ->
                Toolbar(
                    state = tabState,
                    shown = toolbarShown,
                    beside = beside,
                    canScrollUp = canScroll(down = false),
                    canScrollDown = canScroll(down = true),
                    onBack = { if (!controller.back()) onClose() },
                    onAddress = controller::editAddress,
                    onMenu = { controller.openPanel(BrowserPanel.Menu) },
                    onUp = { scroll(down = false) },
                    onLinks = controller::showElements,
                    onArea = controller::startArea,
                    onDown = { scroll(down = true) },
                )
                AreaBar(
                    shown = areaBarShown,
                    onCancel = controller::cancelArea,
                )
            }
            if (panel != BrowserPanel.None) {
                Box(modifier = Modifier.fillMaxSize().blockTouches()) {
                    BrowserPanelContent(
                        panel = panel,
                        controller = controller,
                        speech = speech,
                        tabs = tabs,
                        currentId = currentId,
                        state = tabState,
                        stored = stored,
                        safeBrowsing = safeBrowsing,
                        onClose = onClose,
                    )
                }
            }
        }
    }
}

/**
 * The page, or the start page of a new tab, with what lies over it: progress, a dialog, a notice or
 * the area grid. [coverScroll] belongs to the dialog, the notice or the start page that is shown.
 */
@Composable
private fun PageArea(
    controller: BrowserController,
    tab: BrowserTab?,
    state: TabState?,
    stored: StoredBookmarks,
    safeBrowsing: Boolean,
    coverScroll: ScrollState,
    panelOpen: Boolean,
) {
    val hasPage = tab != null && state?.url != null
    if (tab != null && state != null && hasPage) {
        WebViewHost(tab, state.generation, onTouch = controller::pageTouched, modifier = Modifier.fillMaxSize())
    } else if (!panelOpen) {
        StartPage(controller, state, stored, safeBrowsing, coverScroll)
    }
    if (state != null && state.loading && hasPage) {
        val progress = state.progress / 100f
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (panelOpen || state == null || !hasPage) return
    val dialog = state.dialog
    val notice = state.notice
    when {
        dialog != null -> DialogOverlay(dialog, controller, coverScroll)
        controller.areaMode -> AreaGrid(onSelect = controller::selectArea)
        notice != null -> NoticeOverlay(notice, tab, coverScroll)
    }
}

/** A notice at the bottom of the page. The page above it can still be touched. */
@Composable
private fun NoticeOverlay(notice: BrowserNotice, tab: BrowserTab?, scroll: ScrollState) {
    val text = noticeText(notice)
    Box(
        modifier = Modifier.fillMaxSize().clearOfPauseButton(targetHeight()),
        contentAlignment = Alignment.BottomCenter,
    ) {
        CoverCard(text.title, text.body, scroll, rowsOfButtons = 1, modifier = Modifier.blockTouches().padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (notice.offersReload()) {
                    DwellButton(
                        onClick = { tab?.reload() },
                        gazeId = "browser.notice.reload",
                        modifier = Modifier.weight(1f),
                    ) { ButtonLabel(stringResource(R.string.browser_notice_reload)) }
                }
                DwellButton(
                    onClick = { tab?.dismissNotice() },
                    gazeId = "browser.notice.close",
                    modifier = Modifier.weight(1f),
                    style = DwellButtonStyle.Secondary,
                ) { ButtonLabel(stringResource(R.string.browser_notice_dismiss)) }
            }
        }
    }
}

/** A page's alert, confirm, prompt or leave-page question, answered with large buttons. */
@Composable
private fun DialogOverlay(dialog: PageDialog, controller: BrowserController, scroll: ScrollState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockTouches()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
            .clearOfPauseButton(targetHeight()),
        contentAlignment = Alignment.Center,
    ) {
        val leave = dialog.kind == PageDialog.Kind.LEAVE_PAGE
        val prompt = dialog.kind == PageDialog.Kind.PROMPT
        CoverCard(
            title = stringResource(if (leave) R.string.browser_dialog_leave_title else R.string.browser_dialog_title),
            body = if (leave) stringResource(R.string.browser_dialog_leave_body) else dialog.message,
            scroll = scroll,
            rowsOfButtons = if (prompt) 2 else 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (prompt) {
                DwellButton(
                    onClick = { controller.typeDialogAnswer(dialog) },
                    gazeId = "browser.dialog.answer",
                    modifier = Modifier.fillMaxWidth(),
                ) { ButtonLabel(stringResource(R.string.browser_dialog_answer)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DwellButton(
                    onClick = { controller.answerDialog(confirm = true) },
                    gazeId = "browser.dialog.ok",
                    modifier = Modifier.weight(1f),
                    style = if (prompt) DwellButtonStyle.Secondary else DwellButtonStyle.Primary,
                ) { ButtonLabel(stringResource(if (leave) R.string.browser_dialog_leave else R.string.browser_dialog_ok)) }
                if (dialog.kind != PageDialog.Kind.ALERT) {
                    DwellButton(
                        onClick = { controller.answerDialog(confirm = false) },
                        gazeId = "browser.dialog.cancel",
                        modifier = Modifier.weight(1f),
                        style = DwellButtonStyle.Secondary,
                    ) { ButtonLabel(stringResource(if (leave) R.string.browser_dialog_stay else R.string.browser_dialog_cancel)) }
                }
            }
        }
    }
}

/**
 * A card over the page whose text can be longer than there is room for. Its buttons stay in view
 * while the text scrolls above them, as in Android's own dialogs. Where the buttons would leave the
 * text hardly any room, as on a phone held sideways, both scroll. Either way [scroll] moves it.
 */
@Composable
private fun CoverCard(
    title: String,
    body: String,
    scroll: ScrollState,
    rowsOfButtons: Int,
    modifier: Modifier = Modifier,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val besidesText = (targetHeight() + 12.dp) * rowsOfButtons + 40.dp
    val leastText = LEAST_TEXT_HEIGHT * LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier) {
        if (maxHeight - besidesText >= leastText) {
            NoticeCard(title = title, body = body, scroll = scroll, actions = buttons)
        } else {
            NoticeCard(title = title, body = body, modifier = Modifier.verticalScroll(scroll), actions = buttons)
        }
    }
}

/**
 * Keeps clear of the gaze pause button, which is [buttonHeight] high and at the top right of every
 * screen: below it, or beside it where that would take more than half of a low area, such as the
 * page on a phone held sideways. The button takes at most the right half of the width.
 */
internal fun Modifier.clearOfPauseButton(buttonHeight: Dp): Modifier = layout { measurable, constraints ->
    val strip = (buttonHeight + 8.dp).roundToPx()
    if (constraints.maxHeight < strip * 2) {
        val half = constraints.maxWidth / 2
        val content = measurable.measure(constraints.copy(minWidth = minOf(constraints.minWidth, half), maxWidth = half))
        layout(constraints.maxWidth, content.height) { content.placeRelative(0, 0) }
    } else {
        val content = measurable.measure(constraints.offset(vertical = -strip))
        layout(content.width, content.height + strip) { content.placeRelative(0, strip) }
    }
}

/**
 * Area selection: large cells over the page. Choosing one lists the elements in that part of the
 * page. There are three rows of two. A low page has fewer rows, so that no cell needs to be lower
 * than the target size that the user chose, and three columns if they fit.
 *
 * The cells leave the top strip to the gaze pause button, but the first row's area includes that
 * strip, so nothing on the page is out of reach. Where the strip would leave them no height, on a
 * very small phone in scanning mode, the button covers a part of the last cell instead.
 */
@Composable
private fun AreaGrid(onSelect: (ViewRect) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().blockTouches()) {
        val strip = targetHeight() + 16.dp
        val topInset = if (maxHeight - strip - 8.dp < LEAST_CELL_HEIGHT) 8.dp else strip
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val topPx = with(LocalDensity.current) { topInset.toPx() }.coerceAtMost(heightPx / 2f)
        val rows = ((maxHeight - topInset) / (targetHeight() + 8.dp)).toInt().coerceIn(1, AREA_ROWS)
        val columns = if (rows == AREA_ROWS || maxWidth < LEAST_WIDTH_FOR_MORE_COLUMNS) AREA_COLUMNS else MORE_AREA_COLUMNS
        val rowPx = (heightPx - topPx) / rows
        val cellWidthPx = widthPx / columns
        val roomForName = maxWidth / columns >= LEAST_WIDTH_FOR_AREA_NAME
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = topInset, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (row in 0 until rows) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (column in 0 until columns) {
                        val index = row * columns + column
                        val top = if (row == 0) 0f else topPx + row * rowPx
                        val area = ViewRect(
                            left = column * cellWidthPx,
                            top = top,
                            width = cellWidthPx,
                            height = topPx + (row + 1) * rowPx - top,
                        )
                        DwellButton(
                            onClick = { onSelect(area) },
                            gazeId = "browser.area.$index",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            style = DwellButtonStyle.Frame,
                            contentPadding = Narrow,
                        ) {
                            val name = stringResource(R.string.browser_area_cell, index + 1)
                            ButtonLabel(
                                text = if (roomForName) name else "${index + 1}",
                                modifier = Modifier
                                    .semantics { contentDescription = name }
                                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaBar(shown: Boolean, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().shownOnlyIf(shown).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // In the largest type it needs more room than the toolbar has, whose place this bar takes.
        FittedLabel(
            text = stringResource(R.string.browser_area_title),
            maxSize = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.fontSize.toDp() },
            modifier = Modifier.weight(1f, fill = false).align(Alignment.CenterHorizontally),
            fontWeight = FontWeight.Normal,
        )
        DwellButton(
            onClick = onCancel,
            gazeId = "browser.area.cancel",
            modifier = Modifier.fillMaxWidth(),
            enabled = shown,
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_cancel)) }
    }
}

/**
 * Two rows of large buttons under the page, or three [beside] it that fill the height; laid out but
 * hidden and disabled unless [shown].
 */
@Composable
private fun Toolbar(
    state: TabState?,
    shown: Boolean,
    beside: Boolean,
    canScrollUp: Boolean,
    canScrollDown: Boolean,
    onBack: () -> Unit,
    onAddress: () -> Unit,
    onMenu: () -> Unit,
    onUp: () -> Unit,
    onLinks: () -> Unit,
    onArea: () -> Unit,
    onDown: () -> Unit,
) {
    val hasPage = state?.hasPage == true
    val address: @Composable (Modifier) -> Unit = { AddressButton(state?.url, shown, onAddress, it) }
    val back: @Composable (Modifier) -> Unit = {
        DwellButton(onClick = onBack, gazeId = "browser.back", modifier = it, enabled = shown, style = DwellButtonStyle.Secondary, contentPadding = Compact) {
            ButtonLabel(stringResource(R.string.browser_back))
        }
    }
    val menu: @Composable (Modifier) -> Unit = {
        DwellButton(onClick = onMenu, gazeId = "browser.menu", modifier = it, enabled = shown, style = DwellButtonStyle.Secondary, contentPadding = Compact) {
            ButtonLabel(stringResource(R.string.browser_menu))
        }
    }
    val up: @Composable (Modifier) -> Unit = {
        val description = stringResource(R.string.browser_scroll_up_description)
        DwellButton(onClick = onUp, gazeId = "browser.up", modifier = it, enabled = shown && canScrollUp, contentPadding = Narrow) {
            ButtonLabel(stringResource(R.string.browser_scroll_up), Modifier.semantics { contentDescription = description })
        }
    }
    val links: @Composable (Modifier) -> Unit = {
        DwellButton(onClick = onLinks, gazeId = "browser.links", modifier = it, enabled = shown && hasPage, contentPadding = Narrow) {
            ButtonLabel(stringResource(R.string.browser_links))
        }
    }
    val area: @Composable (Modifier) -> Unit = {
        val description = stringResource(R.string.browser_select_area_description)
        DwellButton(onClick = onArea, gazeId = "browser.area", modifier = it, enabled = shown && hasPage, contentPadding = Narrow) {
            ButtonLabel(stringResource(R.string.browser_select_area), Modifier.semantics { contentDescription = description })
        }
    }
    val down: @Composable (Modifier) -> Unit = {
        val description = stringResource(R.string.browser_scroll_down_description)
        DwellButton(onClick = onDown, gazeId = "browser.down", modifier = it, enabled = shown && canScrollDown, contentPadding = Narrow) {
            ButtonLabel(stringResource(R.string.browser_scroll_down), Modifier.semantics { contentDescription = description })
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().shownOnlyIf(shown).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (beside) {
            ToolbarRow(Modifier.weight(1f)) {
                back(Modifier.fillMaxHeight().widthAtMost(BACK_AND_MENU_SHARE))
                address(Modifier.weight(1f).fillMaxHeight())
            }
            ToolbarRow(Modifier.weight(1f)) { for (button in listOf(menu, links, area)) button(Modifier.weight(1f).fillMaxHeight()) }
            ToolbarRow(Modifier.weight(1f)) { for (button in listOf(up, down)) button(Modifier.weight(1f).fillMaxHeight()) }
        } else {
            // Always one line, empty unless a page is loading, so the page does not change size
            // when loading starts and ends. Beside the page there is no room for it: the bar at
            // the top of the page shows the progress in both forms.
            Text(
                text = if (state != null && state.loading && hasPage) stringResource(R.string.browser_loading, state.progress) else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            // In the largest type, Back and Menu would leave the address too little room for one word.
            BoxWithConstraints {
                val atMostItsShare = Modifier.widthIn(max = maxWidth * BACK_AND_MENU_SHARE)
                ToolbarRow {
                    back(atMostItsShare)
                    address(Modifier.weight(1f))
                    menu(atMostItsShare)
                }
            }
            ToolbarRow { for (button in listOf(up, links, area, down)) button(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ToolbarRow(modifier: Modifier = Modifier, buttons: @Composable RowScope.() -> Unit) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
}

@Composable
private fun AddressButton(url: String?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val address = url?.let { DisplayText.clean(it, ADDRESS_SPOKEN_CHARS) }
    val description = if (address == null) {
        stringResource(R.string.browser_address_empty_description)
    } else {
        stringResource(R.string.browser_address_description, address)
    }
    DwellButton(
        onClick = onClick,
        gazeId = "browser.address",
        modifier = modifier,
        enabled = enabled,
        style = DwellButtonStyle.Secondary,
        contentPadding = Compact,
    ) {
        // The website, not the whole address: of a long address only the beginning fitted, and
        // that can name another website than the one it belongs to (ADR-030).
        val label = Modifier
            .height(targetHeight() - COMPACT_ABOVE * 2)
            .semantics { contentDescription = description }
        if (url == null) {
            val size = with(LocalDensity.current) { LocalTextStyle.current.fontSize.toDp() }
            FittedLabel(stringResource(R.string.browser_address_empty), maxSize = size, modifier = label)
        } else {
            SiteLabel(NavigationPolicy.shownSite(url), modifier = label)
        }
    }
}

/**
 * The page with its buttons below it. In a low window, such as that of a phone held sideways, they
 * left the page hardly any height, so there they stand at its left, over the whole height. In both
 * forms the page has the same place in the composition, so its WebView stays when the form changes.
 *
 * The [buttons] are bars that take turns in one place, and only the one at [shownButtons] is placed
 * (none when null); the others are neither drawn nor touched. All are laid out, and below the page
 * the first decides the height for all, so that no other bar takes room from the page.
 */
@Composable
private fun PageWithButtons(
    page: @Composable () -> Unit,
    shownButtons: Int?,
    modifier: Modifier = Modifier,
    buttons: @Composable (beside: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val beside = isLowWindow(maxWidth, maxHeight)
        val besideWidth = (maxWidth - PAGE_WIDTH).coerceIn(LEAST_BESIDE, MOST_BESIDE)
        Layout(
            content = {
                Box { page() }
                buttons(beside)
            },
        ) { parts, constraints ->
            val width = if (beside) besideWidth.roundToPx().coerceAtMost(constraints.maxWidth) else constraints.maxWidth
            val first = parts[1].measure(Constraints(minWidth = width, maxWidth = width, maxHeight = constraints.maxHeight))
            val height = if (beside) constraints.maxHeight else first.height
            val bars = listOf(first) + parts.drop(2).map { it.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = height)) }
            val left = if (beside) width else 0
            val below = if (beside) 0 else height
            val pageArea = parts[0].measure(Constraints.fixed(constraints.maxWidth - left, constraints.maxHeight - below))
            layout(constraints.maxWidth, constraints.maxHeight) {
                pageArea.place(left, 0)
                if (shownButtons != null) bars.getOrNull(shownButtons)?.place(0, if (beside) 0 else constraints.maxHeight - below)
            }
        }
    }
}

/**
 * Keeps the element's place in the layout when it is not [shown], but draws nothing and leaves it
 * out of the semantics tree, so TalkBack does not offer it. Its buttons must also be disabled, so
 * that neither a touch nor a dwell selects them.
 */
private fun Modifier.shownOnlyIf(shown: Boolean): Modifier =
    if (shown) this else this.alpha(0f).clearAndSetSemantics { }

/**
 * Stops touches from reaching the web page under an overlay: Compose sends a touch only to the
 * topmost element that takes pointer input, and the WebView below receives it otherwise.
 */
internal fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

/** Down to this width a website should need no scrolling sideways (WCAG 2.1, success criterion 1.4.10). */
private val PAGE_WIDTH = 320.dp

/** Of the buttons beside the page. In the least width three stand in a row, as wide as the four below a page of 320 dp. */
private val LEAST_BESIDE = 240.dp
private val MOST_BESIDE = 320.dp

/** The most that each of Back and Menu takes of the toolbar's width. */
private const val BACK_AND_MENU_SHARE = 0.3f

/** About three lines of text in the standard type size: less of a notice is not worth keeping its buttons in view. */
private val LEAST_TEXT_HEIGHT = 96.dp

private val COMPACT_ABOVE = 8.dp
private val Compact = PaddingValues(horizontal = 12.dp, vertical = COMPACT_ABOVE)

/** Up to four buttons share the width: more room for their words ("Σύνδεσμοι"). */
private val Narrow = PaddingValues(horizontal = 6.dp, vertical = 8.dp)

private const val AREA_ROWS = 3
private const val AREA_COLUMNS = 2
private const val MORE_AREA_COLUMNS = 3

/** Three cells of 64 dp with the space around them. */
private val LEAST_WIDTH_FOR_MORE_COLUMNS = 224.dp
private val LEAST_CELL_HEIGHT = 48.dp

/** In a narrower cell a word such as "Περιοχή" would be too small, so it shows only its number. */
private val LEAST_WIDTH_FOR_AREA_NAME = 144.dp

/** What a screen reader says of an address; the button shows its website. */
private const val ADDRESS_SPOKEN_CHARS = 300
