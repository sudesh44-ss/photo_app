# Google Photos Cloud Integration Setup Guide (BYOK)

Glimpse streams photos and videos from multiple Google accounts using the official **Google Photos Picker API** and **Google Identity Services (`AuthorizationClient`)** without storing your cloud library locally (`0 MB` storage footprint unless explicitly downloaded).

Because each user brings their own Google Cloud project (`BYOK`), Glimpse never imposes a shared API quota.

---

## 1. Create a Google Cloud Project
1. Open [Google Cloud Console](https://console.cloud.google.com/).
2. Create a **New Project** (for example, `My Glimpse Cloud`).

## 2. Enable Google Photos Picker API
1. Go to **APIs & Services -> Library**.
2. Search for **`Google Photos Picker API`**.
3. Click **Enable**.

## 3. Configure OAuth Consent Screen
1. Open **APIs & Services -> OAuth consent screen**.
2. Choose **External** and complete app name & developer email.
3. Under **Scopes**, include `https://www.googleapis.com/auth/photospicker.mediaitems.readonly`.
4. Under **Test Users**, add every Gmail address you want to connect in Glimpse (e.g., primary and secondary Gmail accounts).

## 4. Create an Android OAuth Client ID
1. Go to **APIs & Services -> Credentials -> Create Credentials -> OAuth client ID**.
2. Select **Application type: Android**.
3. Open **Glimpse -> Photos -> Account / Settings -> Cloud API & OAuth Credentials** and tap **Copy** on:
   - **Package name:** `com.example.photo`
   - **SHA-1 certificate fingerprint** (read dynamically inside the sheet)
4. Paste both values in Google Cloud Console and click **Create**.
5. Copy the generated **Client ID** (`...apps.googleusercontent.com`), paste it in Glimpse's **Cloud API & OAuth Credentials** sheet, and tap **Verify & Save**.

## 5. Multi-Account Usage
- Tap **`+ Add Gmail`** in the `Photos` tab account switcher bar to link multiple Google accounts.
- Each account stores its OAuth access token encrypted under `AndroidKeyStore` (`AES-256-GCM`) keyed strictly by its `sub` ID, and isolates its cloud photos, albums, People face clusters, and Cloud Recycle Bin completely.
