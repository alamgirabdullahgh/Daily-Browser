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
    val bookmarks get() = "Bookmarks"              // Chrome-এর বাংলায়ও ইংরেজিই থাকে
    val recentTabs get() = t("Recent tabs", "সাম্প্রতিক ট্যাবগুলি")
    val share get() = t("Share…", "শেয়ার করুন…")
    val findInPage get() = t("Find in page", "পৃষ্ঠাতে খুঁজুন")
    val translate get() = t("Translate…", "অনুবাদ করুন…")
    val addToHome get() = t("Add to Home screen", "হোম স্ক্রীনে যোগ করুন")
    val desktopSite get() = t("Desktop site", "ডেস্কটপ সাইট")
    val settings get() = t("Settings", "সেটিংস")
    val help get() = t("Help & feedback", "সহায়তা ও প্রতিবার্তা")
    val updateApp get() = t("Update Daily Browser", "Daily Browser আপডেট করুন")
    val closeAllTabs get() = t("Close all tabs", "সব ট্যাব বন্ধ করুন")
    val searchBox get() = t("Search or type web address", "Search or type web address")
    // নিচের লেখাগুলো Chrome-এর বাংলা সংস্করণ থেকে এখনো যাচাই হয়নি; তাই বাংলায়ও Chrome-এর মতো ইংরেজি ফলব্যাক
    val today get() = "Today"
    val yesterday get() = "Yesterday"
    val noResults get() = "No results"
    val searchHistory get() = "Search history"
    val searchBookmarks get() = "Search bookmarks"
    val historyEmpty get() = "Pages that you visit appear here"
    val bookmarksEmpty get() = "Bookmarks that you save appear here"
    val clearBrowsingData get() = "Delete browsing data..."
    val privacy get() = "Privacy and security"
    val accessibility get() = "Accessibility"
    val siteSettings get() = "Site settings"
    val aboutApp get() = "About Daily Browser"
    val downloadsEmpty get() = "Files that you download appear here"
    val searchTabs get() = "Search your tabs"
    val deleteBrowsingData get() = "Delete browsing data"
}
