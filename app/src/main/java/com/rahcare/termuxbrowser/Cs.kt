package com.rahcare.termuxbrowser

import java.util.Locale

/** Chrome-এর নিজের লেখা: সিস্টেম ভাষা অনুযায়ী (en / bn)। বাংলা শব্দ এমুলেটরের আসল Chrome (bn লোকেল) থেকে নেওয়া। */
object Cs {
    private fun bn() = Locale.getDefault().language == "bn"
    private fun t(en: String, bn: String) = if (bn()) bn else en

    val newTab get() = t("New tab", "নতুন ট্যাব")
    val newIncognito get() = t("New Incognito tab", "নতুন ছদ্মবেশী ট্যাব")
    val history get() = t("History", "ইতিহাস")
    val downloads get() = t("Downloads", "ডাউনলোড")
    val bookmarks get() = t("Bookmarks", "বুকমার্ক")
    val recentTabs get() = t("Recent tabs", "সাম্প্রতিক ট্যাবগুলি")
    val share get() = t("Share…", "শেয়ার করুন...")
    val findInPage get() = t("Find in page", "পৃষ্ঠাতে খুঁজুন")
    val translate get() = t("Translate…", "অনুবাদ করুন…")
    val addToHome get() = t("Add to Home screen", "হোম স্ক্রীনে যোগ করুন")
    val desktopSite get() = t("Desktop site", "ডেস্কটপ সাইট")
    val settings get() = t("Settings", "সেটিংস")
    val addToGroup get() = t("Add to group", "গ্রুপে যোগ করুন")
    val moveToGroup get() = t("Move to group", "অন্য গ্রুপে নিন")
    val help get() = t("Help & feedback", "সহায়তা ও প্রতিবার্তা")
    val updateApp get() = t("Update Daily Browser", "Daily Browser আপডেট করুন")
    val closeAllTabs get() = t("Close all tabs", "সমস্ত ট্যাবগুলি বন্ধ করুন")
    val searchBox get() = t("Search or type web address", "খুঁজুন বা URL লিখুন")
    // Chromium-এর grd/xtb থেকে মিলিয়ে নেওয়া
    val today get() = t("Today", "আজ")
    val yesterday get() = t("Yesterday", "গতকাল")
    val noResults get() = t("No results", "কোন ফলাফল নেই")
    val searchHistory get() = t("Search history", "সার্চের ইতিহাস")
    val clearBrowsingData get() = t("Delete browsing data…", "ব্রাউজ করা ডেটা মুছে দিন…")
    val deleteBrowsingData get() = t("Delete browsing data", "ব্রাউজ করা ডেটা মুছে দিন")
    val timeRange get() = t("Time range", "সময় সীমা")
    val last15Min get() = t("Last 15 minutes", "গত ১৫ মিনিট")
    val lastHour get() = t("Last hour", "শেষ ঘণ্টা")
    val last24Hours get() = t("Last 24 hours", "গত ২৪ ঘণ্টা")
    val last7Days get() = t("Last 7 days", "গত ৭ দিন")
    val last4Weeks get() = t("Last 4 weeks", "গত ৪ সপ্তাহ")
    val allTime get() = t("All time", "শুরু থেকে")
    val browsingHistory get() = t("Browsing history", "ব্রাউজিং ইতিহাস")
    val cookiesAndSiteData get() = t("Cookies and site data", "কুকিজ ও সাইট ডেটা")
    val signsOut get() = t("Signs you out of most sites", "বেশিরভাগ সাইট থেকে আপনাকে সাইন-আউট করিয়ে দেয়")
    val cachedFiles get() = t("Cached images and files", "ক্যাশে করা ছবি এবং ফাইলগুলি")
    val tabsTitle get() = t("Tabs", "ট্যাবগুলি")
    val deleteData get() = t("Delete data", "ডেটা মুছুন")
    val cookiesAllTimeNote get() = t("Deletes from all time, not just this range", "শুধু এই সময়ের নয়, সব সময়েরটা মোছে")
    val allTimeNote get() = t("Deletes from all time", "সব সময়েরটা মোছে")
    val cookiesConfirm get() = t("Cookies cannot be deleted by time range here. Deleting them signs you out of all sites.", "এখানে সময় ধরে কুকি মোছা যায় না। মুছলে সব সাইট থেকে সাইন-আউট হবেন।")
    val deleteAllCookies get() = t("Delete all cookies", "সব কুকি মুছুন")
    val keepCookies get() = t("Keep cookies", "কুকি রেখে দিন")
    val cancel get() = t("Cancel", "বাতিল")
    val dataDeleted get() = t("Browsing data deleted", "ব্রাউজিং ডেটা মোছা হয়েছে")
    fun itemCount(n: Int) = t(if (n == 1) "1 item" else "$n items", "${n}টি আইটেম")
    fun tabCount(n: Int) = t(if (n == 1) "1 tab" else "$n tabs", "${n}টি ট্যাব")
    val privacy get() = t("Privacy and security", "গোপনীয়তা এবং নিরাপত্তা")
    val accessibility get() = t("Accessibility", "ব্যবহারযোগ্যতা")
    val siteSettings get() = t("Site settings", "সাইটের সেটিংস")
    val searchTabs get() = t("Search your tabs", "আপনার ট্যাব সার্চ করুন")
    val basics get() = t("Basics", "বুনিয়াদি")
    val advanced get() = t("Advanced", "উন্নত")
    val notifications get() = t("Notifications", "বিজ্ঞপ্তিগুলি")
    val passwords get() = t("Passwords", "পাসওয়ার্ড")
    val defaultBrowser get() = t("Default browser", "ডিফল্ট ব্রাউজার")
    val languages get() = t("Languages", "ভাষাসমূহ")
    val openNewTab get() = t("Open in new tab", "নতুন ট্যাবে খুলুন")
    val copyLinkAddress get() = t("Copy link address", "লিঙ্ক অ্যাড্রেস কপি করুন")
    val shareLink get() = t("Share link", "লিঙ্ক শেয়ার করুন")
    val downloadImage get() = t("Download image", "ছবি ডাউনলোড করুন")
    val openImageNewTab get() = t("Open image in new tab", "নতুন ট্যাবে ছবি খুলুন")
    // Chrome-এর বাংলা অনুবাদ পাইনি, তাই ইংরেজি
    val searchBookmarks get() = "Search bookmarks"
    val historyEmpty get() = "Pages that you visit appear here"
    val bookmarksEmpty get() = "Bookmarks that you save appear here"
    val downloadsEmpty get() = "Files that you download appear here"
    val aboutApp get() = "About Daily Browser"
}
