# টুল-তালিকা (সব ওয়ার্কস্পেস কাজ শুরুর আগে এটা পড়বে, নতুন করে খুঁজবে না)
মালিকের নির্দেশ: প্রতিটি কাজ নিচের সংশ্লিষ্ট টুল দিয়ে করো। এতে কাজ ভালো হয়, সময় ও টোকেন কম লাগে। তালিকায় না থাকলে তবেই `search_mcp_registry` / `search_skills` / `search_plugins` দিয়ে খোঁজো।
টুল প্রতি ওয়ার্কস্পেসে আলাদা থাকতে পারে; যেটা নেই সেটা এক লাইনে মালিককে জানাও (মালিক সেটিংস থেকে কানেক্টর চালু করেন)।

## কাজ → টুল
| কাজ | টুল |
|---|---|
| অ্যাপ/ওয়েব UI | স্কিল `frontend-design` (আগে পড়ো); পরীক্ষায় Playwright স্ক্রিনশট; `artifact-emulator` |
| ডিজাইন/মকআপ/পোস্টার/ল্যান্ডিং | Artifact টুল, টাইপ `Design`; স্লাইডে `Slides` |
| ডকুমেন্ট (Word/PDF/Excel/PPT) | স্কিল `docx` / `pdf` / `xlsx` / `pptx`; পড়তে `file-reading`, `pdf-reading`; সম্পাদনযোগ্য ডকে Claude Docs কানেক্টর + `docs` স্কিল |
| চার্ট/ডায়াগ্রাম/ইন্টারঅ্যাক্টিভ ব্যাখ্যা | Visualizer (`show_widget`); সাধারণ চার্টে `chart_display_v0` |
| গবেষণা, ডেটাসেট খোঁজা | `web_search` (+`web_fetch`), Firecrawl, SciSpace, alphaXiv (কানেক্ট থাকলে) |
| ডিজাইন ফাইল | Figma (কানেক্ট থাকলে) |
| ছবি খোঁজা | `image_search` |
| কোড, ডেটা প্রসেসিং, গিট | `bash_tool`, `str_replace`, `create_file` |
| হাতের কাজের জন্য নতুন স্কিল বানানো | `skill-creator` |
| মেমোরি | `memory_*` টুল |
| প্রকাশ/শেয়ার | Artifact `publish`; ফাইলের জন্য `present_files` |
| Anthropic-এর নিজের পণ্যের তথ্য | স্কিল `product-self-knowledge` |

## আরও খুঁজতে
- কানেক্টর: `search_mcp_registry` → `suggest_connectors`
- স্কিল/প্লাগইন: `search_skills`, `search_plugins`

## নোট
- লগইন লাগলে `daily-browser-secrets/logins.md` (প্রাইভেট রিপো); পাসওয়ার্ড কোথাও লিখবে না।
- নতুন কানেক্টর/টুল পেলে এই ফাইলে যোগ করো।
