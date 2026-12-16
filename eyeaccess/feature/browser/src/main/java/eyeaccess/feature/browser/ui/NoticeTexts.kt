package eyeaccess.feature.browser.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import eyeaccess.core.engine.browser.BlockReason
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.BookmarkAddResult
import eyeaccess.feature.browser.R
import eyeaccess.feature.browser.session.BrowserNotice
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.CertificateProblem
import eyeaccess.feature.browser.session.LoadFailure

/** A notice's heading and explanation, in the user's language. */
internal data class NoticeText(val title: String, val body: String)

@Composable
internal fun noticeText(notice: BrowserNotice): NoticeText = when (notice) {
    is BrowserNotice.Blocked -> blockedText(notice.reason)
    is BrowserNotice.CertificateError -> NoticeText(
        stringResource(R.string.browser_certificate_title),
        certificateText(notice.problem) + "\n\n" + stringResource(R.string.browser_certificate_no_way_on),
    )
    is BrowserNotice.LoadFailed -> NoticeText(
        stringResource(R.string.browser_load_failed_title),
        stringResource(
            when (notice.cause) {
                LoadFailure.NO_CONNECTION -> R.string.browser_load_failed_no_connection
                LoadFailure.TIMEOUT -> R.string.browser_load_failed_timeout
                LoadFailure.OTHER -> R.string.browser_load_failed_other
            },
        ),
    )
    is BrowserNotice.RendererGone -> NoticeText(
        stringResource(R.string.browser_renderer_title),
        stringResource(if (notice.crashed) R.string.browser_renderer_crashed else R.string.browser_renderer_killed),
    )
    BrowserNotice.SafeBrowsingBlocked -> text(R.string.browser_safe_browsing_title, R.string.browser_safe_browsing_body)
    BrowserNotice.DownloadRefused -> text(R.string.browser_download_title, R.string.browser_download_body)
    BrowserNotice.FileUploadRefused -> text(R.string.browser_upload_title, R.string.browser_upload_body)
    BrowserNotice.PermissionRefused -> text(R.string.browser_permission_title, R.string.browser_permission_body)
    BrowserNotice.DialogsBlocked -> text(R.string.browser_dialogs_blocked_title, R.string.browser_dialogs_blocked_body)
    BrowserNotice.UpgradedToHttps -> text(R.string.browser_upgraded_title, R.string.browser_upgraded_body)
    BrowserNotice.NotAnAddress -> text(R.string.browser_not_address_title, R.string.browser_not_address_body)
    BrowserNotice.WebViewUnavailable -> text(R.string.browser_unavailable_title, R.string.browser_unavailable_body)
    BrowserNotice.TooManyTabs -> NoticeText(
        stringResource(R.string.browser_too_many_tabs_title),
        pluralStringResource(R.plurals.browser_tabs_full, BrowserSession.MAX_TABS, BrowserSession.MAX_TABS),
    )
    is BrowserNotice.BookmarkSaved -> NoticeText(
        stringResource(R.string.browser_bookmarks_title),
        when (notice.result) {
            BookmarkAddResult.ADDED -> stringResource(R.string.browser_bookmark_added)
            BookmarkAddResult.UPDATED -> stringResource(R.string.browser_bookmark_updated)
            BookmarkAddResult.FULL ->
                pluralStringResource(R.plurals.browser_bookmark_full, Bookmark.MAX_BOOKMARKS, Bookmark.MAX_BOOKMARKS)
        },
    )
    BrowserNotice.BookmarkNotPossible -> text(R.string.browser_bookmarks_title, R.string.browser_bookmark_not_possible)
    is BrowserNotice.DataCleared -> NoticeText(
        stringResource(R.string.browser_clear_data),
        stringResource(if (notice.cleared) R.string.browser_clear_data_done else R.string.browser_clear_data_unavailable),
    )
    BrowserNotice.ActionFailed -> text(R.string.browser_not_done_title, R.string.browser_action_failed)
    BrowserNotice.TextNotEntered -> text(R.string.browser_not_done_title, R.string.browser_text_failed)
}

@Composable
private fun text(title: Int, body: Int) = NoticeText(stringResource(title), stringResource(body))

@Composable
private fun blockedText(reason: BlockReason): NoticeText = when (reason) {
    BlockReason.NOT_SECURE -> text(R.string.browser_blocked_not_secure_title, R.string.browser_blocked_not_secure_body)
    BlockReason.OPENS_ANOTHER_APP -> text(R.string.browser_blocked_other_app_title, R.string.browser_blocked_other_app_body)
    BlockReason.UNSUPPORTED -> text(R.string.browser_blocked_unsupported_title, R.string.browser_blocked_unsupported_body)
    BlockReason.CREDENTIALS_IN_ADDRESS -> text(R.string.browser_blocked_credentials_title, R.string.browser_blocked_credentials_body)
    BlockReason.MALFORMED -> text(R.string.browser_blocked_malformed_title, R.string.browser_blocked_malformed_body)
    BlockReason.TOO_LONG -> text(R.string.browser_blocked_too_long_title, R.string.browser_blocked_too_long_body)
}

@Composable
private fun certificateText(problem: CertificateProblem): String = stringResource(
    when (problem) {
        CertificateProblem.DATE -> R.string.browser_certificate_date
        CertificateProblem.WRONG_SITE -> R.string.browser_certificate_wrong_site
        CertificateProblem.UNTRUSTED -> R.string.browser_certificate_untrusted
        CertificateProblem.OTHER -> R.string.browser_certificate_other
    },
)

/** Whether a notice offers Reload: when the page itself did not load or stopped. */
internal fun BrowserNotice.offersReload(): Boolean =
    this is BrowserNotice.LoadFailed || this is BrowserNotice.RendererGone
