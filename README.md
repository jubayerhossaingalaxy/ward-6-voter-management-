# ৬ নং ওয়ার্ড ভোটার অনুসন্ধান (Ward 6 Voter Search)

**নির্মাতা:** মোঃ শাকিল  
**প্ল্যাটফর্ম:** Native Android (Kotlin + Jetpack Compose + Material 3)  
**স্থাপত্য:** Local-First Room SQLite + Minimal Firebase RBAC Metadata + Firebase AI Logic

## মূল বৈশিষ্ট্যসমূহ
- **স্থানীয়-প্রথম ডেটাবেস (Room SQLite):** সব রেকর্ড, এলাকা, PDF ইমপোর্ট ইতিহাস, তৈরি করা ডকুমেন্ট, লোকাল অ্যাক্টিভিটি লগ ও ব্যাকআপ মেটাডেটা শুধুমাত্র ডিভাইসে সংরক্ষিত থাকে।
- **ন্যূনতম ক্লাউড RBAC (Cloud Firestore):** কেবলমাত্র `users`, SHA-256 হ্যাশকৃত `invitations`, `registrationRequests`, এবং অপরিবর্তনীয় `auditLogs` সংরক্ষিত হয়। কোনো মূল রেকর্ড বা PDF ক্লাউডে যায় না।
- **৫-স্তরের ভূমিকা-ভিত্তিক অনুমোদন:** `SUPER_ADMIN`, `ADMIN`, `MANAGER`, `DATA_ENTRY`, `VIEWER` — রুট-লেভেল ও অ্যাকশন-লেভেল গার্ড এবং শূন্য-বিশ্বাস (zero-trust) `firestore.rules` সহ।
- **বাংলা PDF ইঞ্জিন:** স্থানীয় `Android PdfRenderer` ভিত্তিক বাউন্ডেড-মেমোরি প্রসেসিং, ১/২/৩-কলাম পৃথকীকরণ (পার্শ্ববর্তী কলাম মার্জ প্রতিরোধ), স্ক্যান ইমেজ প্রিপ্রসেসিং (অটসু থ্রেশহোল্ড), এবং ১০-ফিক্সচার রিগ্রেশন স্যুট (A–J)।
- **অন-ডিভাইস বাংলা OCR (Tesseract 5.5.1):** স্ক্যানকৃত পৃষ্ঠা থেকে প্রকৃত টেক্সট শনাক্তকরণ (`ben.traineddata` + `eng.traineddata` অ্যাপে বান্ডেল করা, কোনো ক্লাউড আপলোড নেই); প্রতিটি OCR খসড়া "ম্যানুয়াল যাচাই প্রয়োজন" হিসেবে চিহ্নিত এবং অনুমোদনের আগে `REVIEW_IMPORTS` অনুমতি প্রয়োজন। OCR ইঞ্জিন অনুপস্থিত হলে কোনো রেকর্ড তৈরি করা হয় না। নির্ভুলতার পরিমাপ: [BENGALI_OCR_TEST_REPORT.md](docs/qa/BENGALI_OCR_TEST_REPORT.md)।
- **নিরপেক্ষ A4 PDF ডকুমেন্ট জেনারেটর:** আসল `Hind Siliguri` (OFL) বাংলা ফন্টসহ A4 রিপোর্ট তৈরি, Android `PrintManager` প্রিন্টিং ও `FileProvider` শেয়ার।
- **এনক্রিপ্টেড ব্যাকআপ ও ৯-ধাপের রিস্টোর:** Android Keystore `AES-256-GCM` এনক্রিপশন ও `SHA-256` অখণ্ডতা যাচাইসহ ম্যানুয়াল স্থানীয় ব্যাকআপ ও সেফটি ব্যাকআপসহ রিস্টোর।
- **Gemini AI স্টুডিও (Firebase AI Logic + App Check):** `gemini-4-carbon` (High Thinking), `gemini-helium`, `gemini-3.5-flash-lite` (স্বয়ংক্রিয় ফেইলওভার) এবং `gemini-nano-banana-3` (1K / 2K / 4K ব্যানার তৈরি)।
- **এমারেল্ড ডিজাইন সিস্টেম:** `SYSTEM` / `LIGHT` / `DARK` থিম মোড, `Hind Siliguri` ও `JetBrains Mono` ফন্ট, এবং কমপ্যাক্ট ও ট্যাবলেট স্ক্রিনের জন্য অ্যাডাপ্টিভ নেভিগেশন।

## অতিরিক্ত ডকুমেন্টেশন
- [AGENTS.md](AGENTS.md)
- [ADR 001: DI ও অথেন্টিকেশন](docs/architecture/ADR/001-di-and-auth.md)
- [থ্রেট মডেল ও নিরাপত্তা নীতি](docs/security/THREAT_MODEL.md)
- [সীমাবদ্ধতা ও রিলিজ নোট](docs/release/KNOWN_LIMITATIONS.md)
