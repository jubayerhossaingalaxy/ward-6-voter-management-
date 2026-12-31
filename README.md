<div align="center">

# ৬ নং ওয়ার্ড ভোটার অনুসন্ধান

### Ward 6 Voter Search — Local-First Android App

**ভোটার রেকর্ড খোঁজা, বাংলা PDF থেকে তথ্য তোলা, ডকুমেন্ট তৈরি আর নিরাপদ ব্যাকআপ — সবকিছু নিজের ফোনেই, ক্লাউডে রেকর্ড না পাঠিয়ে।**

[![CI](https://github.com/jubayerhossaingalaxy/ward-6-voter-management-/actions/workflows/ci.yml/badge.svg)](https://github.com/jubayerhossaingalaxy/ward-6-voter-management-/actions/workflows/ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-minSdk%2024%20%7C%20targetSdk%2037-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/unit%20tests-94%2F94%20passing-brightgreen)

**নির্মাতা:** মোঃ শাকিল

</div>

---

## 📑 সূচিপত্র (Contents)

- [এই অ্যাপ কী করে](#-এই-অ্যাপ-কী-করে)
- [মূল বৈশিষ্ট্য (Features)](#-মূল-বৈশিষ্ট্য-features)
- [গোপনীয়তা: ডেটা কোথায় থাকে](#-গোপনীয়তা-ডেটা-কোথায়-থাকে)
- [ভূমিকা ও অনুমতি (Roles & Permissions)](#-ভূমিকা-ও-অনুমতি-roles--permissions)
- [স্থাপত্য (Architecture)](#-স্থাপত্য-architecture)
- [নিজে Build করা (Build from Source)](#-নিজে-build-করা-build-from-source)
- [Test চালানো](#-test-চালানো)
- [প্রজেক্টের গঠন (Project Structure)](#-প্রজেক্টের-গঠন-project-structure)
- [ডকুমেন্টেশন](#-ডকুমেন্টেশন)
- [জানা সীমাবদ্ধতা (Known Limitations)](#-জানা-সীমাবদ্ধতা-known-limitations)
- [সাধারণ প্রশ্ন (FAQ)](#-সাধারণ-প্রশ্ন-faq)

---

## 🎯 এই অ্যাপ কী করে

একটি ওয়ার্ডের ভোটার তালিকা সামলানো মানে হাজার হাজার রেকর্ড, বাংলা PDF, ছাপানো তালিকা আর অনেক মানুষের হাতে কাজ ভাগ করে দেওয়া। এই অ্যাপ সেই পুরো কাজটা এক জায়গায় আনে:

1. **খুঁজুন** — এলাকা অনুযায়ী ভোটার রেকর্ড মুহূর্তে অনুসন্ধান
2. **তুলুন** — বাংলা PDF (ডিজিটাল বা স্ক্যান করা) থেকে OCR দিয়ে রেকর্ডের খসড়া তৈরি, মানুষের যাচাইয়ের পরেই সংরক্ষণ
3. **তৈরি করুন** — A4 রিপোর্ট, নোটিশ ব্যানার, প্রার্থী প্রোফাইল — বাংলা ফন্টসহ PDF
4. **ছাপুন** — Bluetooth / USB / নেটওয়ার্ক প্রিন্টারে সরাসরি প্রিন্ট
5. **সুরক্ষিত রাখুন** — এনক্রিপ্টেড ব্যাকআপ, ৫-স্তরের অনুমতি, অপরিবর্তনীয় অডিট লগ

> **সবচেয়ে বড় কথা:** ভোটার রেকর্ড কখনো ক্লাউডে যায় না। সব রেকর্ড ফোনের নিজের ডেটাবেসে থাকে (নিচে [গোপনীয়তা](#-গোপনীয়তা-ডেটা-কোথায়-থাকে) অংশ দেখুন)।

---

## ✨ মূল বৈশিষ্ট্য (Features)

| বৈশিষ্ট্য | বিবরণ |
|---|---|
| 🔍 **রেকর্ড অনুসন্ধান** | এলাকা (পদুঘর, উলাক, বাড়ীখালী) অনুযায়ী দ্রুত খোঁজা, রেকর্ডের বিস্তারিত দেখা ও ব্যবস্থাপনা |
| 📄 **বাংলা PDF ইঞ্জিন** | `PdfRenderer`-ভিত্তিক bounded-memory প্রসেসিং, ১/২/৩-কলাম আলাদা করা (পাশের কলাম মিশে যাওয়া রোধ), Otsu threshold দিয়ে স্ক্যান পরিষ্কার করা |
| 👁️ **অন-ডিভাইস বাংলা OCR** | Tesseract 5.5.1, বাংলা+English মডেল অ্যাপেই বান্ডেল — স্ক্যান পৃষ্ঠা ক্লাউডে পাঠাতে হয় না। প্রতিটি খসড়া "ম্যানুয়াল যাচাই প্রয়োজন" চিহ্নিত, অনুমতি ছাড়া সংরক্ষণ হয় না |
| 🖨️ **ইউনিভার্সাল প্রিন্ট হাব** | Bluetooth (Classic + BLE), USB, নেটওয়ার্ক ও Android সিস্টেম প্রিন্ট; ESC/POS ও লেবেল প্রিন্টার ড্রাইভার, প্রিন্টার নিজে চেনার ব্যবস্থা |
| 📝 **ডকুমেন্ট জেনারেটর** | আসল Hind Siliguri (OFL) বাংলা ফন্টে A4 রিপোর্ট, ডিজাইন স্টুডিও, প্রার্থী তথ্য প্রোফাইল, `PrintManager` প্রিন্ট ও শেয়ার |
| 🔐 **এনক্রিপ্টেড ব্যাকআপ** | Android Keystore `AES-256-GCM` + `SHA-256` অখণ্ডতা যাচাই; ৯-ধাপের রিস্টোর, আগের ডেটার সেফটি ব্যাকআপসহ |
| 👥 **৫-স্তরের অনুমতি (RBAC)** | SUPER_ADMIN → VIEWER পর্যন্ত ভূমিকা, স্ক্রিন-লেভেল ও অ্যাকশন-লেভেল গার্ড, আমন্ত্রণ কোড (শুধু SHA-256 হ্যাশ সংরক্ষিত) |
| 🤖 **Gemini AI স্টুডিও** | Firebase AI Logic + App Check দিয়ে AI সহায়ক ও নোটিশ ব্যানার তৈরি (কোনো API key অ্যাপে নেই) |
| 🎨 **এমারেল্ড ডিজাইন সিস্টেম** | Light / Dark / System থিম, Hind Siliguri + JetBrains Mono ফন্ট, ফোন ও ট্যাবলেটের জন্য adaptive navigation |
| 🧪 **Guest Demo Mode** | আসল ডেটা ছোঁয়া ছাড়াই আলাদা demo পরিবেশে অ্যাপ ঘুরে দেখা |

---

## 🛡️ গোপনীয়তা: ডেটা কোথায় থাকে

এই অ্যাপের মূল নীতি **Local-First** — সংবেদনশীল ডেটা ডিভাইস ছাড়ে না।

| ডেটা | কোথায় থাকে |
|---|---|
| ভোটার রেকর্ড, এলাকা, PDF ইমপোর্ট ইতিহাস | ✅ শুধু ফোনে (Room SQLite) |
| তৈরি ডকুমেন্ট, লোকাল অ্যাক্টিভিটি লগ, ব্যাকআপ | ✅ শুধু ফোনে |
| ব্যবহারকারীর ভূমিকা, আমন্ত্রণ (হ্যাশ), নিবন্ধন আবেদন, অডিট লগ | ☁️ Cloud Firestore (শুধু এইটুকুই) |
| রেকর্ড বা PDF ক্লাউডে আপলোড | ❌ কখনোই না — Firebase Storage / Realtime Database / Cloud Functions ব্যবহারই হয় না |

আরও বিস্তারিত: [থ্রেট মডেল ও নিরাপত্তা নীতি](docs/security/THREAT_MODEL.md) · [Firestore নিরাপত্তা রিপোর্ট](docs/qa/FIRESTORE_SECURITY_REPORT.md)

---

## 👥 ভূমিকা ও অনুমতি (Roles & Permissions)

| ভূমিকা | কে | মূল ক্ষমতা |
|---|---|---|
| `SUPER_ADMIN` | সর্বোচ্চ প্রশাসক | সবকিছু, ভূমিকা বরাদ্দ, অ্যাকাউন্ট বাতিল, প্রত্যাখ্যাত আবেদন মুছে আবার আমন্ত্রণ |
| `ADMIN` | প্রশাসক | ব্যবহারকারী ব্যবস্থাপনা, আমন্ত্রণ, আবেদন অনুমোদন, অডিট লগ |
| `MANAGER` | ব্যবস্থাপক | রেকর্ড ও ইমপোর্ট তদারকি, পরিসংখ্যান |
| `DATA_ENTRY` | ডেটা এন্ট্রি | রেকর্ড তৈরি, PDF ইমপোর্ট |
| `VIEWER` | দর্শক | শুধু দেখা ও অনুসন্ধান |

- লগইন **Google Sign-In** দিয়ে (Credential Manager) — কোনো হার্ডকোড করা admin পাসওয়ার্ড নেই
- অফলাইনে ক্যাশ করা সেশন সর্বোচ্চ **৭ দিন** চলে, তারপর অনলাইনে আবার যাচাই বাধ্যতামূলক
- পুরো ম্যাট্রিক্স: [Role Permission Matrix](docs/qa/ROLE_PERMISSION_MATRIX.md)

---

## 🏗️ স্থাপত্য (Architecture)

```mermaid
flowchart TB
    subgraph Phone["📱 ফোন (সব আসল ডেটা এখানেই)"]
        UI["Jetpack Compose UI<br/>40 screens · Material 3"]
        VM["ViewModel + RBAC Guards"]
        Room[("Room SQLite<br/>রেকর্ড · এলাকা · লগ")]
        PDF["PDF Engine + Tesseract OCR<br/>(on-device)"]
        Print["Universal Printer Engine<br/>BT · USB · Network"]
        Backup["Encrypted Backup<br/>AES-256-GCM · Keystore"]
        UI --> VM
        VM --> Room
        VM --> PDF
        VM --> Print
        VM --> Backup
    end
    subgraph Cloud["☁️ Firebase (শুধু metadata)"]
        Auth["Google Sign-In"]
        FS[("Firestore<br/>users · invitations (hash)<br/>registrationRequests · auditLogs")]
        AI["Firebase AI Logic<br/>Gemini + App Check"]
    end
    VM -. "ভূমিকা যাচাই" .-> FS
    UI -. "লগইন" .-> Auth
    VM -. "AI অনুরোধ" .-> AI
```

**Tech stack:** Kotlin 2.4 · Jetpack Compose (Material 3) · Room · KSP · Firebase (Auth, Firestore, AI Logic, App Check) · Tesseract4Android 5.5.1 · Gradle 9.3.1 · AGP 9.1.1

---

## 🔨 নিজে Build করা (Build from Source)

### যা লাগবে

| জিনিস | সংস্করণ |
|---|---|
| JDK | **21** (Temurin সুপারিশ করা) |
| Android SDK | Platform **37.0** (`platforms;android-37.0`), Build-Tools **37.0.0** |
| Android Studio | সর্বশেষ (অথবা শুধু command line-এও চলবে) |

### ধাপে ধাপে

**ধাপ ১ — Code নামান**

```bash
git clone https://github.com/jubayerhossaingalaxy/ward-6-voter-management-.git
cd ward-6-voter-management-
```

**ধাপ ২ — `google-services.json` বসান** ⚠️

এই ফাইলটা নিরাপত্তার কারণে repo-তে নেই। [Firebase Console](https://console.firebase.google.com/) → Project settings → Your apps থেকে ডাউনলোড করে `app/` ফোল্ডারে রাখুন:

```
app/google-services.json
```

> এই ফাইল ছাড়া build হবে না — Google Sign-In-এর `default_web_client_id` এই ফাইল থেকেই তৈরি হয়।

**ধাপ ৩ — Debug keystore বানান** (একবারই)

```bash
keytool -genkeypair -keystore debug.keystore -alias androiddebugkey \
  -storepass android -keypass android -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

**ধাপ ৪ — Build করুন**

```bash
./gradlew :app:assembleDebug
```

APK পাবেন এখানে: `app/build/outputs/apk/debug/app-debug.apk`

Windows-এ `gradlew.bat` ব্যবহার করুন। Android Studio দিয়ে খুললেও একইভাবে Run করা যাবে।

---

## 🧪 Test চালানো

```bash
# Unit test (JVM + Robolectric) — 94টি test
./gradlew :app:testDebugUnitTest

# Android Lint (0 error থাকা বাধ্যতামূলক)
./gradlew :app:lintDebug

# Firestore security rules test (emulator দিয়ে)
npm ci
npm run test:rules
```

> Rules test-এর জন্য **Node 20+** আর **JDK 25+** লাগবে (firebase-tools 16-এর emulator পুরোনো Java নেয় না)।

**CI:** GitHub Actions-এ একই build + test + lint + rules test সাজানো আছে, তবে তা **শুধু manual** চলে — push করলেই নিজে থেকে run হয় না। চালাতে চাইলে repo-র **Actions** tab → **CI** → **Run workflow**। সর্বশেষ যাচাই করা ফল: unit test **94/94 pass**, lint **0 error**, rules test **pass**।

---

## 📂 প্রজেক্টের গঠন (Project Structure)

```
ward-6-voter-management-
├── app/src/main/java/com/example/
│   ├── core/          # database (Room), navigation, security, datastore
│   ├── data/          # PDF/OCR engine, repository, Firebase, demo
│   ├── domain/        # model, RBAC, use-case
│   ├── printer/       # universal printer engine (driver/transport/renderer)
│   └── ui/            # Compose screens: auth, records, pdf, admin, studio…
├── app/src/test/      # 94টি JVM + Robolectric unit test
├── app/src/main/assets/tessdata/   # বাংলা + English OCR মডেল
├── firestore.rules    # zero-trust Firestore security rules
├── firestore.test.js  # rules-এর emulator test
├── docs/              # audit, QA report, security, release note
├── tools/             # OCR benchmark script
└── .github/workflows/ # manual CI (build + test + lint + rules)
```

---

## 📚 ডকুমেন্টেশন

| বিষয় | লিংক |
|---|---|
| প্রজেক্টের নিয়ম ও স্থাপত্য সিদ্ধান্ত | [AGENTS.md](AGENTS.md) · [ADR 001: DI ও অথেন্টিকেশন](docs/architecture/ADR/001-di-and-auth.md) |
| নিরাপত্তা | [থ্রেট মডেল](docs/security/THREAT_MODEL.md) · [Security Findings](docs/qa/SECURITY_FINDINGS.md) · [RBAC Audit](docs/qa/FINAL_RBAC_AUDIT.md) |
| বাংলা OCR | [OCR Test Report](docs/qa/BENGALI_OCR_TEST_REPORT.md) |
| প্রিন্টার | [Printer Compatibility](docs/qa/PRINTER_COMPATIBILITY_REPORT.md) · [Printing Test Report](docs/qa/PRINTING_TEST_REPORT.md) |
| QA ও অগ্রগতি | [Execution Progress](docs/qa/EXECUTION_PROGRESS.md) · [Full Feature Regression](docs/qa/FULL_FEATURE_REGRESSION.md) · [Accessibility Report](docs/qa/ACCESSIBILITY_REPORT.md) |
| রিলিজ | [Known Limitations](docs/release/KNOWN_LIMITATIONS.md) |

---

## ⚠️ জানা সীমাবদ্ধতা (Known Limitations)

সৎভাবে যা এখনো বাকি বা সীমিত — পুরো তালিকা [KNOWN_LIMITATIONS.md](docs/release/KNOWN_LIMITATIONS.md)-এ:

- **আসল ডিভাইসে যাচাই বাকি:** OCR, প্রিন্টার ও Keystore backup-এর native অংশ emulator/JVM-এ যতটা সম্ভব যাচাই হয়েছে; আসল ফোনে স্ক্যান করা ভোটার তালিকা দিয়ে পরীক্ষা এখনো হয়নি
- **OCR নির্ভুলতা** স্ক্যানের মানের ওপর নির্ভর করে — তাই প্রতিটি খসড়ায় মানুষের যাচাই বাধ্যতামূলক রাখা হয়েছে
- **অফলাইন সেশন** সর্বোচ্চ ৭ দিন; তারপর অনলাইন যাচাই লাগবেই (নিরাপত্তার জন্য ইচ্ছাকৃত)
- **AI ব্যানার তৈরি** বেশি ব্যবহারে Firebase Blaze billing লাগতে পারে
- Lint-এ **0 error**, তবে কিছু style warning রয়ে গেছে (কার্যকারিতায় প্রভাব নেই)

---

## ❓ সাধারণ প্রশ্ন (FAQ)

**Build-এ `default_web_client_id` error আসছে কেন?**
`app/google-services.json` বসানো হয়নি। উপরের [ধাপ ২](#-নিজে-build-করা-build-from-source) দেখুন।

**ভোটার রেকর্ড কি Google-এর সার্ভারে যায়?**
না। রেকর্ড, PDF, ব্যাকআপ — সব ফোনেই থাকে। Firestore-এ শুধু ব্যবহারকারীর ভূমিকা, হ্যাশ করা আমন্ত্রণ কোড, নিবন্ধন আবেদন আর অডিট লগ থাকে।

**ইন্টারনেট ছাড়া চলবে?**
রেকর্ড খোঁজা, PDF/OCR, ডকুমেন্ট, প্রিন্ট, ব্যাকআপ — সব অফলাইনে চলে। শুধু লগইন যাচাই, admin কাজ আর AI ফিচারে ইন্টারনেট লাগে।

**কোন Android সংস্করণ লাগবে?**
Android 7.0 (API 24) বা তার বেশি।

**APK এত বড় কেন (~63 MB)?**
বাংলা+English OCR মডেল আর Tesseract-এর native library (সব CPU ধরনের জন্য) অ্যাপেই বান্ডেল করা — যাতে স্ক্যান করা পৃষ্ঠা ক্লাউডে পাঠাতে না হয়।

---

<div align="center">

**৬ নং ওয়ার্ড ভোটার অনুসন্ধান** · নির্মাতা: মোঃ শাকিল

*রেকর্ড আপনার ফোনেই, নিয়ন্ত্রণ আপনার হাতেই।*

</div>
