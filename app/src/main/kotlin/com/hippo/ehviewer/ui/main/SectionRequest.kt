package com.hippo.ehviewer.ui.main

import com.ehviewer.core.util.logcat

internal fun sectionRequest(tab: String, page: Int, first: Boolean = page == 1) {
    logcat("SUBTAB-REQ") { "site=${tab.substringBefore('-')} tab=$tab page=$page first=$first" }
}
