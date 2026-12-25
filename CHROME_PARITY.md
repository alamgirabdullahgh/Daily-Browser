# Chrome-এর সাথে মিল: আছে / নেই

উৎস: chromium/chromium (main_preferences.xml, TabbedAppMenuPropertiesDelegate, omnibox)। মালিকের স্থায়ী নির্দেশ: "নেই" তালিকা থেকে একটার পর একটা যোগ করতে থাকো, প্রতিবার জিজ্ঞেস করতে হবে না। যোগ হলে এই ফাইল হালনাগাদ করো। ফোনে পরীক্ষা না হওয়া পর্যন্ত "আছে" মানে শুধু বিল্ড সফল।

## আছে
- ঠিকানা-বার: ফোকাস-পর্দা, সাজেশন, মাইক, লেন্স, সম্পর্কিত ও সাম্প্রতিক খোঁজ
- লম্বা চাপ: লিংক, ছবি, ট্যাব-সংখ্যা, ঠিকানা, সাজেশন, টাইল
- ⋮ মেনু: নতুন ট্যাব/Incognito, History (ভেতরে Delete browsing data), Downloads, Bookmarks, Recent tabs, Share, Find, Translate, Add to home, Desktop site, Settings, Help
- Settings: Search engine, Passwords, Privacy (Delete browsing data), Notifications, Default browser, Accessibility (লেখার আকার), Site settings (ক্যামেরা, মাইক, লোকেশন, পপ-আপ), Languages, Downloads, About
- ⋮ মেনু: Zoom (শুধু লেখার আকার), Open with
- History ও Bookmarks: লম্বা চাপে একাধিক বাছাই (নতুন ট্যাব, Incognito, কপি, শেয়ার, সম্পাদনা, মোছা); Homepage সেটিং; Downloads-এ একাধিক বাছাই (শেয়ার, মোছা)
- Site settings: third-party cookies, সাইটভেদে ক্যামেরা/মাইক/লোকেশনের পছন্দ মনে রাখা ও রিসেট
- ⋮ মেনুর ক্রম ও Add to group (Chromium 159-এর ফোন-মেনু অনুযায়ী)। "Save and share/More tools" সাবমেনু ফোনে যোগ হবে না: SubmenusInAppMenu ফিচারটি Chromium 159-এ ডিফল্টে বন্ধ
- ট্যাব-তালিকা: নতুন ট্যাব, Select tabs (গ্রিডের ভেতরে), Close all, টেনে সাজানো

- Delete browsing data: পূর্ণ পর্দা, Time range (৬টি), ইতিহাস/কুকি/ক্যাশ/ট্যাব/সাইট সেটিংস, শুরুর বাছাই Chromium-এর মতো (প্রথম তিনটি, শেষ ঘণ্টা)। তফাত: WebView-এ কুকি/ক্যাশ সময় ধরে মোছা যায় না (কুকির আগে জিজ্ঞেস করে); Autofill ডেটা ও পাসওয়ার্ডের সারি নেই; ওয়ার্কস্পেস ট্যাব বন্ধ হয় না

- Site settings: JavaScript; লিংকের Preview page; ছবি কপি ও শেয়ার; Bookmarks-এ ফোল্ডার
- Settings: Address bar (উপরে/নিচে), Theme (ডার্ক, প্রাথমিক), Safety check (প্রাথমিক)
- ট্যাব-গ্রুপ: টেনে বা Select tabs থেকে গ্রুপ, রং, গুটানো কার্ড, গ্রুপ খোলা, নাম বদল (এমুলেটরে যাচাই; ফোনে নয়)

- ডার্ক থিম: হোম, মেনু, ট্যাব-তালিকা, পাতা, ঠিকানা, History, Bookmarks, Downloads, Settings (এমুলেটরে যাচাই; থিম বদলালে অ্যাপ নতুন করে খুলতে হয়)
- Settings → Tabs → Inactive tabs (Never/7/14/21 দিন, ডিফল্ট 21), ট্যাব-তালিকায় আলাদা ভাগ ও Close all (এমুলেটরে যাচাই)। Chrome-এর স্বয়ংক্রিয় মুছে ফেলা ও ডুপ্লিকেট আর্কাইভ নেই
- Settings-এর মূল পাতা: Chromium-এর ক্রম, আইকনহীন সারি, Autofill and passwords ও Appearance উপ-পাতা (এমুলেটরে যাচাই)

## নেই (এই ক্রমে)
1. Settings: Autofill-এর ঠিকানা/পেমেন্ট পর্দা

## সম্ভব নয় (Android WebView-এর অ্যাপ)
- Google অ্যাকাউন্ট সিঙ্ক, Chrome-এর পাসওয়ার্ড ম্যানেজার, এক্সটেনশন-নির্ভর বা Chrome-এর ভেতরের Google সেবা

## মালিকের পছন্দ (Chrome-এর চেয়ে আগে)
- ⋮ মেনুতে আলাদা "ব্রাউজিং ডেটা মুছুন" সারি রাখা যাবে না; মোছার কাজ History-র ভেতর থেকে।

- ⋮ মেনু পরিচ্ছন্ন রাখতে হবে: অটোমেশন, GitHub, ডেভেলপার ইত্যাদি Settings → "ওয়ার্কস্পেস ও অটোমেশন"-এ।

- একই পর্দায় বা দুই জায়গায় একই কাজের বোতাম রাখা যাবে না (Chrome-এ থাকলেও)। সংস্করণ+শেয়ার সারি ⋮ মেনুতেই থাকবে।
