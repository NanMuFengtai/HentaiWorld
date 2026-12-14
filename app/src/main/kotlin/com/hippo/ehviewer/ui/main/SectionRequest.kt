package com.hippo.ehviewer.ui.main

internal fun sectionRequest(tab: String, page: Int, first: Boolean = page == 1) {
    android.util.Log.i("SUBTAB-REQ", "site=${tab.substringBefore('-')} tab=$tab page=$page first=$first")
}
