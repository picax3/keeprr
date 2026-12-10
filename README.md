# keeprr 

A minimalistic 'no-ad-cramped' Android media downloader built with **Kotlin** and **Jetpack Compose** that fetches direct video streams from URLs and saves them locally to device storage.

## Features

* **URL Input & Validation:** Supports HTTP/HTTPS links with URI keyboard actions and real-time status feedback.
* **Redirect & Stream Extraction:** Runs network requests on `Dispatchers.IO`, follows HTTP redirects, and extracts direct video URLs from pages.
* **Direct `MediaStore` Saving:** Saves downloaded videos directly into `Downloads/Keeprr` without relying on `DownloadManager`.

## Tech Stack

* **Language & UI:** Kotlin, Jetpack Compose
* **Networking & Storage:** `HttpURLConnection`, Kotlin Coroutines (`Dispatchers.IO`), Android `MediaStore`

## Setup

1. Clone the repository: `git clone git@github.com:picax3/keeprr.git`
2. Open the project in **Android Studio**.
3. Build and run on an Android device (requires `INTERNET` permission in `AndroidManifest.xml`).
