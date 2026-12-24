package eyeaccess.feature.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.core.engine.browser.ElementKind
import eyeaccess.core.engine.browser.NavigationPolicy
import eyeaccess.core.engine.browser.PageElement
import eyeaccess.core.engine.browser.PageFieldKind
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.StoredBookmarks
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.DwellToggle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import eyeaccess.core.ui.components.widthAtMost
import eyeaccess.core.ui.theme.targetHeight
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.ui.components.SpeakButton
import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.feature.browser.R
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.BrowserTab
import eyeaccess.feature.browser.session.TabState

/** The panel that covers the page; each is an ordinary EyeAccess screen whose Back closes it. */
@Composable
internal fun BrowserPanelContent(
    panel: BrowserPanel,
    controller: BrowserController,
    speech: SpeechOutput?,
    tabs: List<BrowserTab>,
    currentId: Long?,
    state: TabState?,
    stored: StoredBookmarks,
    safeBrowsing: Boolean,
    onClose: () -> Unit,
) {
    when (panel) {
        BrowserPanel.None -> Unit
        BrowserPanel.Menu -> MenuPanel(controller, tabs.size, state, safeBrowsing, onClose)
        BrowserPanel.Tabs -> TabsPanel(controller, tabs, currentId)
        BrowserPanel.Bookmarks -> BookmarksPanel(controller, stored)
        BrowserPanel.ClearData -> ClearDataPanel(controller)
        is BrowserPanel.Elements -> ElementsPanel(controller, panel, speech)
        is BrowserPanel.Options -> OptionsPanel(controller, panel)
    }
}

@Composable
private fun MenuPanel(
    controller: BrowserController,
    tabCount: Int,
    state: TabState?,
    safeBrowsing: Boolean,
    onClose: () -> Unit,
) {
    EyeAccessScreen(title = stringResource(R.string.browser_menu_title), onBack = controller::closePanel) {
        DwellButton(
            onClick = controller::goForward,
            gazeId = "browser.menu.forward",
            modifier = Modifier.fillMaxWidth(),
            enabled = state?.canGoForward == true,
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_forward)) }
        DwellButton(
            onClick = controller::reloadOrStop,
            gazeId = "browser.menu.reload",
            modifier = Modifier.fillMaxWidth(),
            enabled = state?.url != null,
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(if (state?.loading == true) R.string.browser_stop else R.string.browser_reload)) }
        DwellButton(
            onClick = { controller.openPanel(BrowserPanel.Tabs) },
            gazeId = "browser.menu.tabs",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_tabs, tabCount, BrowserSession.MAX_TABS)) }
        DwellButton(
            onClick = { controller.openPanel(BrowserPanel.Bookmarks) },
            gazeId = "browser.menu.bookmarks",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_bookmarks)) }
        DwellButton(
            onClick = controller::bookmarkPage,
            gazeId = "browser.menu.addBookmark",
            modifier = Modifier.fillMaxWidth(),
            enabled = state?.url != null,
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_add_bookmark)) }
        DwellButton(
            onClick = { controller.openPanel(BrowserPanel.ClearData) },
            gazeId = "browser.menu.clearData",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_clear_data)) }
        Text(
            text = stringResource(if (safeBrowsing) R.string.browser_safe_browsing_on else R.string.browser_safe_browsing_off),
            style = MaterialTheme.typography.bodyLarge,
        )
        DwellButton(
            onClick = onClose,
            gazeId = "browser.menu.closeBrowser",
            modifier = Modifier.fillMaxWidth(),
        ) { ButtonLabel(stringResource(R.string.browser_close_browser)) }
    }
}

@Composable
private fun TabsPanel(controller: BrowserController, tabs: List<BrowserTab>, currentId: Long?) {
    EyeAccessScreen(title = stringResource(R.string.browser_tabs_title), onBack = controller::closePanel) {
        for (tab in tabs) {
            key(tab.id) {
                val state by tab.state.collectAsStateWithLifecycle()
                val name = tabName(state)
                val closeDescription = stringResource(R.string.browser_tab_close_description, name)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    DwellButton(
                        onClick = { controller.selectTab(tab.id) },
                        gazeId = "browser.tab.${tab.id}",
                        modifier = Modifier.weight(1f),
                        style = if (tab.id == currentId) DwellButtonStyle.Primary else DwellButtonStyle.Secondary,
                    ) { TabLabel(name, shownNow = tab.id == currentId) }
                    DwellButton(
                        onClick = { controller.closeTab(tab.id) },
                        gazeId = "browser.tab.close.${tab.id}",
                        modifier = Modifier.widthAtMost(BESIDE_A_NAME),
                        style = DwellButtonStyle.Secondary,
                    ) {
                        ButtonLabel(
                            text = stringResource(R.string.browser_tab_close),
                            modifier = Modifier.semantics { contentDescription = closeDescription },
                        )
                    }
                }
            }
        }
        if (tabs.size < BrowserSession.MAX_TABS) {
            DwellButton(
                onClick = controller::newTab,
                gazeId = "browser.tab.new",
                modifier = Modifier.fillMaxWidth(),
            ) { ButtonLabel(stringResource(R.string.browser_tab_new)) }
        } else {
            Text(
                text = pluralStringResource(R.plurals.browser_tabs_full, BrowserSession.MAX_TABS, BrowserSession.MAX_TABS),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/**
 * A tab's name and, for the tab on the screen, that it is shown now. That has a line of its own:
 * behind the name it was cut off by any long title, and then only the button's colour told it.
 */
@Composable
private fun TabLabel(name: String, shownNow: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ButtonLabel(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (shownNow) ButtonLabel(stringResource(R.string.browser_tab_current), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun tabName(state: TabState): String = when {
    state.title.isNotBlank() -> state.title
    state.url != null -> NavigationPolicy.shownSite(state.url)
    else -> stringResource(R.string.browser_tab_untitled)
}

@Composable
private fun BookmarksPanel(controller: BrowserController, stored: StoredBookmarks) {
    EyeAccessScreen(title = stringResource(R.string.browser_bookmarks_title), onBack = controller::closePanel) {
        if (stored.wereReset) {
            Text(stringResource(R.string.browser_bookmarks_reset), style = MaterialTheme.typography.bodyLarge)
        }
        if (stored.items.isEmpty()) {
            Text(stringResource(R.string.browser_bookmarks_empty), style = MaterialTheme.typography.bodyLarge)
        }
        stored.items.forEachIndexed { index, bookmark ->
            key(bookmark.url) {
                BookmarkRow(index, bookmark, onOpen = controller::openBookmark, onRemove = controller::removeBookmark)
            }
        }
    }
}

@Composable
private fun BookmarkRow(index: Int, bookmark: Bookmark, onOpen: (Bookmark) -> Unit, onRemove: ((Bookmark) -> Unit)?) {
    val removeDescription = stringResource(R.string.browser_bookmark_remove_description, bookmark.title)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        DwellButton(
            onClick = { onOpen(bookmark) },
            gazeId = if (onRemove == null) "browser.start.bookmark.$index" else "browser.bookmark.$index",
            modifier = Modifier.weight(1f),
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(bookmark.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (onRemove != null) {
            DwellButton(
                onClick = { onRemove(bookmark) },
                gazeId = "browser.bookmark.remove.$index",
                modifier = Modifier.widthAtMost(BESIDE_A_NAME),
                style = DwellButtonStyle.Secondary,
            ) {
                ButtonLabel(
                    text = stringResource(R.string.browser_bookmark_remove),
                    modifier = Modifier.semantics { contentDescription = removeDescription },
                )
            }
        }
    }
}

@Composable
private fun ClearDataPanel(controller: BrowserController) {
    EyeAccessScreen(title = stringResource(R.string.browser_clear_data), onBack = controller::closePanel) {
        Text(stringResource(R.string.browser_clear_data_question), style = MaterialTheme.typography.bodyLarge)
        DwellButton(
            onClick = controller::clearBrowsingData,
            gazeId = "browser.clearData.confirm",
            modifier = Modifier.fillMaxWidth(),
        ) { ButtonLabel(stringResource(R.string.browser_clear_data_confirm)) }
        DwellButton(
            onClick = controller::closePanel,
            gazeId = "browser.clearData.cancel",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_cancel)) }
    }
}

@Composable
private fun ElementsPanel(controller: BrowserController, panel: BrowserPanel.Elements, speech: SpeechOutput?) {
    val title = stringResource(if (panel.inArea) R.string.browser_area_links_title else R.string.browser_links_title)
    EyeAccessScreen(title = title, onBack = controller::closePanel) {
        val elements = panel.elements
        when {
            elements == null -> Text(stringResource(R.string.browser_links_loading), style = MaterialTheme.typography.bodyLarge)
            elements.isEmpty() -> Text(stringResource(R.string.browser_links_none), style = MaterialTheme.typography.bodyLarge)
            else -> {
                if (panel.incomplete) {
                    Text(stringResource(R.string.browser_links_incomplete), style = MaterialTheme.typography.bodyLarge)
                }
                val from = panel.page * BrowserPanel.PAGE_SIZE
                val shown = elements.subList(from.coerceAtMost(elements.size), (from + BrowserPanel.PAGE_SIZE).coerceAtMost(elements.size))
                Text(
                    text = stringResource(R.string.browser_links_range, from + 1, from + shown.size, elements.size),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (speech != null) {
                    // The labels of this page of the list, never the values of fields (ADR-041).
                    val spoken = shown.map { elementLabel(it) }.joinToString(separator = ".\n")
                    SpeakButton(
                        text = spoken,
                        language = VoiceChoice.languageOf(spoken),
                        speech = speech,
                        gazeId = "browser.speakList",
                        label = stringResource(R.string.browser_speak_list),
                    )
                }
                shown.forEachIndexed { offset, element ->
                    key(element.token) {
                        DwellButton(
                            onClick = { controller.choose(element) },
                            gazeId = "browser.element.$offset",
                            modifier = Modifier.fillMaxWidth(),
                            style = DwellButtonStyle.Secondary,
                        ) { ButtonLabel(elementLabel(element), maxLines = 3, overflow = TextOverflow.Ellipsis) }
                    }
                }
                PageButtons(
                    page = panel.page,
                    hasMore = from + shown.size < elements.size,
                    onPage = controller::showPage,
                )
            }
        }
    }
}

@Composable
private fun OptionsPanel(controller: BrowserController, panel: BrowserPanel.Options) {
    EyeAccessScreen(title = stringResource(R.string.browser_options_title), onBack = controller::closePanel) {
        val options = panel.options
        when {
            options == null -> Text(stringResource(R.string.browser_links_loading), style = MaterialTheme.typography.bodyLarge)
            options.options.isEmpty() -> Text(stringResource(R.string.browser_options_none), style = MaterialTheme.typography.bodyLarge)
            else -> {
                val all = options.options
                val from = panel.page * BrowserPanel.PAGE_SIZE
                val shown = all.subList(from.coerceAtMost(all.size), (from + BrowserPanel.PAGE_SIZE).coerceAtMost(all.size))
                Text(
                    text = stringResource(R.string.browser_links_range, from + 1, from + shown.size, all.size),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Column(
                    modifier = if (options.multiple) Modifier else Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    shown.forEachIndexed { offset, option ->
                        val label = option.label.ifBlank { stringResource(R.string.browser_no_name) }
                        val choose = { controller.chooseOption(panel.element, option.index) }
                        if (options.multiple) {
                            DwellToggle(
                                checked = option.selected,
                                onCheckedChange = { choose() },
                                label = label,
                                gazeId = "browser.option.$offset",
                            )
                        } else {
                            DwellOption(
                                selected = option.selected,
                                onSelect = choose,
                                label = label,
                                gazeId = "browser.option.$offset",
                            )
                        }
                    }
                }
                PageButtons(page = panel.page, hasMore = from + shown.size < all.size, onPage = controller::showPage)
            }
        }
    }
}

@Composable
private fun PageButtons(page: Int, hasMore: Boolean, onPage: (Int) -> Unit) {
    if (page == 0 && !hasMore) return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DwellButton(
            onClick = { onPage(page - 1) },
            gazeId = "browser.list.previous",
            modifier = Modifier.weight(1f),
            enabled = page > 0,
            style = DwellButtonStyle.Secondary,
        ) { ButtonLabel(stringResource(R.string.browser_links_previous)) }
        DwellButton(
            onClick = { onPage(page + 1) },
            gazeId = "browser.list.next",
            modifier = Modifier.weight(1f),
            enabled = hasMore,
        ) { ButtonLabel(stringResource(R.string.browser_links_next)) }
    }
}

/** "Kind: name", for example "Link: Contact us". Names are plain text already (DisplayText). */
@Composable
private fun elementLabel(element: PageElement): String {
    val kind = stringResource(
        when (element.kind) {
            ElementKind.LINK -> R.string.browser_kind_link
            ElementKind.BUTTON -> R.string.browser_kind_button
            ElementKind.TEXT_FIELD ->
                if (element.field == PageFieldKind.PASSWORD) R.string.browser_kind_password else R.string.browser_kind_field
            ElementKind.CHECKBOX -> R.string.browser_kind_checkbox
            ElementKind.RADIO -> R.string.browser_kind_radio
            ElementKind.SELECT -> R.string.browser_kind_select
            ElementKind.OTHER -> R.string.browser_kind_other
        },
    )
    val name = element.name.ifBlank { stringResource(R.string.browser_no_name) }
    return stringResource(R.string.browser_element, kind, name)
}

/**
 * A new tab's page: how to start, the experimental notice, the Safe Browsing state and the most
 * recent bookmarks. A notice for the tab (for example "Not an address") comes first.
 */
@Composable
internal fun StartPage(
    controller: BrowserController,
    state: TabState?,
    stored: StoredBookmarks,
    safeBrowsing: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Below the gaze pause button at the top right.
            .padding(start = 16.dp, end = 16.dp, top = targetHeight() + 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val notice = state?.notice
        if (notice != null) {
            val text = noticeText(notice)
            NoticeCard(title = text.title, body = text.body) {
                DwellButton(
                    onClick = { controller.dismissNotice() },
                    gazeId = "browser.notice.close",
                    modifier = Modifier.fillMaxWidth(),
                    style = DwellButtonStyle.Secondary,
                ) { ButtonLabel(stringResource(R.string.browser_notice_dismiss)) }
            }
        }
        Text(
            text = stringResource(R.string.browser_start_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(stringResource(R.string.browser_start_body), style = MaterialTheme.typography.bodyLarge)
        for ((index, bookmark) in stored.items.take(START_BOOKMARKS).withIndex()) {
            key(bookmark.url) {
                BookmarkRow(index, bookmark, onOpen = controller::openBookmark, onRemove = null)
            }
        }
        NoticeCard(
            title = stringResource(R.string.browser_experimental_title),
            body = stringResource(R.string.browser_experimental_body),
        )
        Text(
            text = stringResource(if (safeBrowsing) R.string.browser_safe_browsing_on else R.string.browser_safe_browsing_off),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** The most of the width that Close and Remove take beside the name of a tab or a bookmark. */
private const val BESIDE_A_NAME = 0.45f

/** How many bookmarks a new tab offers; the rest are under Menu, Bookmarks. */
private const val START_BOOKMARKS = 3
