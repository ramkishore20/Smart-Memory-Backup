 📷 SmartBackup — Intelligent Photo Backup App

> Automatically recognizes faces in your photos and backs them up 
> to the correct Google Drive account — completely hands-free.

[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://android.com)
[![Java](https://img.shields.io/badge/Language-Java-orange.svg)](https://java.com)
[![Google Drive](https://img.shields.io/badge/Storage-Google%20Drive-blue.svg)](https://drive.google.com)
[![ML Kit](https://img.shields.io/badge/AI-Google%20ML%20Kit-red.svg)](https://developers.google.com/ml-kit)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

---

## 🎯 The Problem

My sister's Google account ran out of free storage (15GB limit).

Creating new accounts and **manually sorting photos** into different 
accounts was painful and time consuming.

There had to be a better way.

---

## 💡 The Solution

**SmartBackup** uses on-device face recognition to automatically 
detect who is in each photo — and silently backs it up to that 
person's designated Google Drive account.

No manual sorting. No approval needed. Fully automatic.

---

## ✨ How It Works
📸 You take a photo
↓
👁️ App detects it automatically in background
↓
🧠 Face recognition runs on device
↓
🔍 Matches face to registered person
↓
☁️ Uploads to their linked Google Drive
↓
🔔 You get a notification — done!

**Example:**

| Person in Photo | Uploads To |
|---|---|
| Sister | family@gmail.com |
| College friend | college@gmail.com |
| Boss | work@gmail.com |
| Unknown person | default account |
| Sister + Friend | Both accounts |

---

## 🔒 Privacy First

> **Your face data never leaves your phone.**

- ✅ All face recognition happens **on-device**
- ✅ Face embeddings stored in **local database only**
- ✅ Only the **photo itself** is uploaded to Drive
- ✅ No third party servers involved
- ✅ No face data sent anywhere

---

## 📱 App Screens

### 1. Main Screen
- Add multiple Google accounts
- See storage quota per account (Free / Used / Total)
- Access person management
- Auto backup status indicator

### 2. Register Person Screen
- Enter person's name
- Link to a Google account
- Select 3–5 face photos from gallery
- App extracts face embeddings automatically
- Saved permanently to local database

### 3. Registered People Screen
- View all registered people
- See linked accounts per person
- See number of face scans saved
- Delete people when needed

### 4. Auto Backup (Background)
- Runs silently — no user action needed
- Detects new camera photos automatically
- Processes face recognition in background
- Uploads to correct Drive account
- Shows notification after backup

---

## 🏗️ Architecture
SmartBackup/
├── MainActivity.java              ← Main screen + accounts
├── RegisterPersonActivity.java    ← Register people
├── PeopleListActivity.java        ← View registered people
├── PhotoDetectorService.java      ← Background photo watcher
├── BackupWorker.java              ← Full backup pipeline
├── FaceDetectorHelper.java        ← ML Kit face detection
├── FaceEmbedder.java              ← Face → 128D vector
├── FaceMatcher.java               ← Match faces to people
├── MatchResult.java               ← Match result model
├── Person.java                    ← Database entity
├── FaceEmbedding.java             ← Database entity
├── PersonDao.java                 ← Database queries
└── AppDatabase.java               ← Room database instance

---

## 🔧 Tech Stack

| Category | Technology |
|---|---|
| **Language** | Java |
| **Platform** | Android (API 26+) |
| **Face Detection** | Google ML Kit |
| **Face Embeddings** | Custom Feature Extractor (128D) |
| **Local Database** | Room (SQLite) |
| **Background Service** | WorkManager + ForegroundService |
| **Photo Detection** | MediaStore ContentObserver |
| **Cloud Storage** | Google Drive API v3 |
| **Authentication** | OAuth 2.0 + AccountManager |
| **Threading** | ExecutorService |

---

## 📊 Complete Data Flow
ONE TIME SETUP:
──────────────
Open App
→ Add Google accounts (family / college / work)
→ Register Sister → link to family@gmail.com
→ Register Friend → link to college@gmail.com
→ Done forever
AUTOMATIC BACKUP (runs forever after setup):
────────────────────────────────────────────
Camera takes photo
→ PhotoDetectorService detects new file
→ BackupWorker triggered via WorkManager
→ Bitmap loaded from file path
→ ML Kit detects faces in photo
→ FaceEmbedder extracts 128D vectors
→ FaceMatcher compares with database
→ Match found → get linked account
→ Build Drive service for that account
→ Upload photo to SmartBackup folder
→ Show notification with result

---

## 🧠 Face Recognition Details

The face recognition system works in 3 stages:

**Stage 1 — Detection**
Google ML Kit scans photo
Returns bounding boxes around each face

**Stage 2 — Embedding**
Each face region is extracted
Converted into 128-dimensional vector
Using color histogram + spatial grid + edge detection
This vector is the face "fingerprint"

**Stage 3 — Matching**
New face vector compared against database
Uses cosine similarity algorithm
Threshold: 70% similarity = match
Returns person name + confidence score

---

## 🗄️ Database Structure

```sql
TABLE persons:
  id            INTEGER PRIMARY KEY
  name          TEXT
  linkedAccount TEXT
  createdAt     INTEGER

TABLE face_embeddings:
  id          INTEGER PRIMARY KEY
  personId    INTEGER (foreign key → persons.id)
  embedding   TEXT (128 float values)
  capturedAt  INTEGER
```

---

## ⚙️ Setup & Installation

### Prerequisites
- Android Studio (latest)
- Android phone (API 26 / Android 8.0+)
- Google account(s)

### Step 1 — Clone Repository
```bash
git clone https://github.com/Thirumurugan2730/SamrtBackup.git
cd SamrtBackup
```

### Step 2 — Setup Google Cloud Console

Go to console.cloud.google.com
Create project: SmartBackup
Enable Google Drive API
Create OAuth credentials:

Android client (with SHA-1)
Web client


Add your email as test user in OAuth consent screen


### Step 3 — Add SHA-1 to Google Cloud
```bash
# In Android Studio terminal:
./gradlew signingReport

# Copy SHA-1 fingerprint
# Paste in Google Cloud Console → OAuth → Android Client
```

### Step 4 — Build & Run
Open in Android Studio
Click Run (▶)

### Step 5 — First Time Use

Open app
Tap "+ Add Google Account"
Select your Google accounts
Allow Drive access when prompted
Tap "Add New Person"
Enter name + select account + pick 3 photos
Done — app runs automatically from here


---

## 🚀 Key Features

- **Multi-Account Support** — Distribute photos across multiple free Google accounts
- **On-Device AI** — Face recognition never uses internet
- **Fully Automatic** — Works in background without any user input
- **Smart Routing** — Group photos upload to multiple accounts simultaneously
- **Unknown Face Handling** — Unrecognized faces go to default account
- **Storage Dashboard** — See free/used storage per account in real time
- **Boot Persistence** — Auto restarts after phone reboot
- **Privacy Focused** — Zero face data leaves the device

---

## 📈 Project Stats

| Metric | Value |
|---|---|
| Total Java Files | 12 |
| XML Layouts | 5 |
| Lines of Code | ~3,000+ |
| Database Tables | 2 |
| Google APIs Used | 2 |
| ML Models Used | 2 |
| Activities | 4 |
| Background Services | 2 |

---

## 🎯 Why I Built This

This project was born from a real problem — my sister ran out of 
Google's free 15GB storage and was losing memories because photos 
weren't being backed up.

Instead of just paying for storage, I built a system that:
- Uses **multiple free accounts** as one intelligent storage pool
- **Automatically organizes** photos by relationship context
- **Protects privacy** by keeping all AI processing on-device

This is not just a technical project — it solves a real problem 
that millions of people face every day.

---

## 🏆 Technical Challenges Solved

| Challenge | Solution |
|---|---|
| Multi-account OAuth conflicts | Queue-based one-by-one authorization |
| TFLite model compatibility | Built custom 128D feature extractor |
| Upload timeout on large photos | Image resize + retry with backoff |
| Background service killed | WorkManager + START_STICKY service |
| Duplicate photo processing | LastProcessedPath tracking |
| Unknown faces routing | Default account fallback system |

---

## 👨‍💻 Author

**Thirumurugan**
- GitHub: [@Thirumurugan2730](https://github.com/Thirumurugan2730)
- Project: [SmartBackup](https://github.com/Thirumurugan2730/SamrtBackup)

---

## 📄 License
MIT License — Free to use, modify and distribute

---

<div align="center">

**⭐ If this project helped you, please give it a star!**

Built with ❤️ to solve a real problem

</div>
