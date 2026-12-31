# ProImage Studio

**ProImage Studio** is a fast, 100% ad-free, privacy-first, **offline-first native Android application** built with **Kotlin, Jetpack Compose, and Material Design 3**. It packs **60 professional image, PDF, document, video, GIF, ID card, exam preset, and AI smart tools** across **15 organized categories** — with zero wait timers, zero external CDN dependencies, and instant on-device processing for **55 offline tools** plus **5 Gemini-powered Online AI tools**.

---

## Key Highlights

- **100% Ad-Free & Zero Wait Timers** — Open any tool and process files immediately with no ads, countdowns, or paywalls.
- **Offline-First Architecture (55 / 60 Tools)** — All core image, PDF, DOCX, EXIF, GIF, and MP4 tools execute locally on-device using native Android APIs (`Canvas`, `Bitmap`, `PdfRenderer`, `PdfDocument`, `MediaCodec`, `MediaMuxer`, `ExifInterface`, and pure-Kotlin OOXML/ZIP/binary encoders).
- **Gemini Online AI Suite (5 Tools)** — Powered by **Firebase AI Logic (`Firebase.ai`)** with **App Check**, clearly badged with an **AI** indicator and graceful offline handling (plus explicit offline fallbacks for object removal and upscaling).
- **Bilingual Instant Search (English + Hindi)** — Search instantly by tool name, format, exam, or target size (e.g., `50KB`, `Passport`, `PAN`, `PDF`, `OCR`, `Flipkart`, `DOCX`, `Invoice`, `पासपोर्ट`, `फ्लिपकार्ट`, `चालान`).
- **Persistent Local Quick Tray** — Save any loaded or processed file to the app-private local tray and send it directly into another compatible tool (e.g., *Crop → Resize → Compress → Image to PDF*) in one tap without re-uploading.
- **Modern Animated Material 3 UI** — Custom glossy 3D crystal prism adaptive launcher icon, jewel-toned per-category gradient icons across all chips, headers, and cards, spring press animations, staggered reveals, live pulsing connectivity indicator, and Light/Dark theme persistence.
- **Zero-Permission Media Selection** — Uses the Android Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument`) so no broad storage permissions are required.
- **Adaptive & Responsive Layouts** — Built for phones, foldables, and tablets using `BoxWithConstraints`, bottom `NavigationBar` on compact screens, `NavigationRail` on expanded screens, edge-to-edge system bar insets, and minimum `48.dp` interactive touch targets.

---

## Complete Tool Catalog (60 Tools • 15 Categories)

### 1. Compress & Size *(Offline)*
- **Exact Size Compressor** — Real binary-search Canvas compression loop strictly targeting `5KB, 10KB, 15KB, 20KB, 25KB, 30KB, 40KB, 50KB, 60KB, 70KB, 80KB, 90KB, 100KB, 150KB, 200KB, 300KB, 500KB, 1MB, 2MB`, or custom KB/MB input (with automatic smooth dimension step-down if quality alone exceeds target size). Supports bulk processing with ZIP export.
- **Increase Image Size** — Safely boosts JPEG file size to a target KB/MB using high quality and harmless JPEG comment padding without corrupting image readability.

### 2. Resize & DPI *(Offline)*
- **Resizer (PX / CM / MM / IN)** — Unit-accurate resizing with aspect-ratio lock, bulk resize, and print-ready dimensions.
- **DPI Checker & Converter** — Reads and rewrites genuine **JPEG JFIF APP0** and **PNG pHYs** (with valid CRC32) DPI headers.

### 3. Govt Exam & Passport *(Offline)*
- **Passport Photo & A4 Sheet** — Presets for `3.5×4.5 cm`, `2×2 inch`, `3×4 inch`, `4×6 inch`, `600×600 px`, `Square Crop (1:1)`, and lossless **`Crop PNG`**, plus printable A4 sheets with cut lines.
- **SSC / UPSC / PAN Presets** — Official size, DPI, and KB-capped presets for photos and signatures.
- **Add Name & Date/DOB** — Adds a clean, customizable bottom strip with candidate name and photo/exam date.

### 4. Crop, Split & Social *(Offline)*
- **Crop, Rotate & Shapes** — Free/ratio crop, freehand lasso crop, circle crop, flip, rotate, and straighten with touch scroll-locking (`awaitEachGesture`).
- **Grid Splitter (IG Maker)** — Splits photos into custom rows × columns tiles and exports as ZIP.
- **Social Media Presets** — Instagram No-Crop, WhatsApp DP, Facebook, and YouTube Banner framing.

### 5. Format & PDF Suite *(Offline)*
- **Format Converter & ICO** — Converts between `JPG`, `PNG`, `WEBP`, genuine 24-bit `BMP`, favicon `ICO`, and explicitly includes **`JFIF → JPG`** and **`AVIF → JPG`**.
- **Image to PDF (Exact KB)** — Multi-image PDF builder with target limits including `≤50KB, ≤100KB, ≤150KB, ≤200KB, ≤250KB, ≤300KB, ≤400KB, ≤500KB, ≤1MB, ≤2MB`.
- **PDF to JPG / PNG** — Renders every PDF page locally via `PdfRenderer` and exports single images or ZIP.
- **Merge & Split PDF** — Combines multiple PDFs or extracts specific page ranges.

### 6. Merge, Sign & Creators *(Offline)*
- **Merge, Join & Collage** — Photo + Signature joiner and 2 / 3 / 4 / 6 grid collage builder.
- **Watermark, Text & Border** — Tiled text/logo watermarks with opacity, angle, and crisp frames.
- **Signature Maker** — Smooth freehand touch signature pad or cursive typed signatures exported as transparent PNG or 10–20KB JPG.
- **Text to Handwriting** — Renders text onto A4 lined or plain paper with selectable ink styles as PNG or PDF.
- **Math / LaTeX to Image** — Offline mathematical formula renderer exported as crisp PNG.
- **Color Palette Extractor** — Extracts top 8 dominant colors with HEX and RGB codes.

### 7. Effects, Censor & BG *(Offline)*
- **Effects & Filters** — Brightness, contrast, blur, sharpen, B&W, pixel art, and tonal presets.
- **Blur & Pixelate Censor** — Freehand brush or box selection to obscure faces, ID numbers, and sensitive details.
- **Quick Background Changer** — Chroma-key background removal plus erase/restore touch brush with White / Red / Blue / custom fills.

### 8. AI Smart Tools *(Online AI — Gemini)*
- **AI Image to Text (OCR)** — High-accuracy Hindi and English text extraction powered by Gemini.
- **AI Smart Enhancer** — Intelligent exposure, clarity, unblur, and background tuning plan powered by Gemini.
- **Remove Object / Text / Logo** — Paint a mask over unwanted areas for Gemini (`gemini-nano-banana-2.1`) image editing, with an explicit **Offline Smart Patch Fallback** when offline.
- **AI Upscaler & Unblur (2×/4×)** — Gemini AI clarity enhancement with an explicit **Offline 2×/4× Bicubic + Unsharp Mask Fallback**.
- **AI Face Portrait Generator** — Generates synthetic portraits from text prompts via Gemini (`gemini-nano-banana-2.1`).

> **Note:** Live cloud image generation/editing with `gemini-nano-banana-2.1` via Firebase AI Logic requires the Firebase project to be on the Blaze plan. All offline fallback tools work immediately without internet or cloud billing.

### 9. Advanced Formats & Dev *(Offline)*
- **HEIC to JPG / PNG** — Offline HEIC/HEIF photo converter.
- **SVG to PNG / JPG** — Renders vector SVG files onto Canvas at custom resolution/scale via `androidsvg-aar`.
- **Base64 ↔ Image Studio** — Encodes images to Data URI / Raw Base64 with one-tap copy, and decodes Base64 strings back into previewable/downloadable images.
- **GIF Maker & Splitter** — Builds animated `GIF89a` files from multiple photos with adjustable frame delay, or extracts frames as ZIP.

### 10. Indian ID & Exam Specials *(Offline)*
- **Signature BG Cleaner** — Adaptive threshold + contrast cleanup removes gray/yellow paper shadows to produce crisp dark ink on pure white or transparent PNG, with 1-click 10–20KB JPG export.
- **ID Card Front-Back Merger** — Aligns Aadhaar, PAN, Voter ID, or Driving License front & back side-by-side or stacked on an A4/Card canvas (JPG or PDF).
- **NEET / JEE / GATE / IBPS** — Dedicated presets for NEET, JEE, GATE, IBPS/SBI (Photo, Signature, Left Thumb Impression, Handwritten Declaration), RRB, and State Police exams.

### 11. Metadata & Privacy *(Offline)*
- **EXIF / Metadata Viewer** — Inspects camera make/model, date taken, dimensions, orientation, ISO, and GPS coordinates.
- **EXIF / Metadata Remover** — Cleanly strips GPS and camera metadata by re-encoding before sharing.

### 12. Advanced PDF Utilities *(Offline)*
- **Compress Existing PDF** — Re-encodes PDF pages to target under `100KB`, `200KB`, `500KB`, or `1MB`.
- **Organize PDF Pages** — Visual page management to rotate (`90°/180°`), reorder (up/down), or delete pages.
- **PDF Page Numbers & Watermark** — Stamps diagonal text watermarks and `Page X of N` numbering.

### 13. Creative & Utility Lab *(Offline)*
- **Eyedropper Color Picker** — Tap anywhere on an image with a magnifier to read exact HEX, RGB, and HSL values.
- **Replace Color Tool** — Swaps any color range with adjustable tolerance.
- **Sketch, Sepia & ASCII Art** — Pencil sketch, vintage sepia, vignette, and ASCII art PNG export.
- **Meme Generator** — Classic top/bottom Impact-style captions with crisp outlines.
- **QR Code Generator & Scanner** — Generates Text, URL, WiFi, and UPI QR codes (PNG) and scans QR codes from images offline via `zxing-core`.

### 14. Video & GIF Studio *(Offline)*
- **Photos to MP4 Slideshow** — Combines multiple photos with adjustable slide duration, aspect ratios, and cross-fade transitions into H.264/AVC MP4 via `MediaCodec` + `MediaMuxer`.
- **MP4 to JPG Frame Extractor** — Scrubs video timeline or auto-extracts frames at intervals into a downloadable ZIP.
- **Video to GIF Converter** — Selects start/end trim range and FPS from a local video to encode an animated GIF.
- **GIF Compressor & Text Overlay** — Shrinks GIF file size/FPS/scale or overlays styled captions onto GIF frames.

### 15. E-Commerce, Word & PDF Pro *(Offline)*
- **Flipkart 4×6 Label Cropper** — Auto-crops Flipkart shipping label PDFs into thermal-printer-ready `4×6"` (`288×432 pt`) PDFs with adjustable crop guides and SKU footer toggle.
- **Increase PDF Size (KB/MB)** — Safely pads PDFs with xref-safe `%` comment lines after `%%EOF` to reach exact target sizes.
- **N-up PDF (2 / 4 / 6 per Sheet)** — Arranges 2, 4, or 6 PDF pages onto a single printable A4 sheet.
- **Visual PDF Editor** — Renders PDF pages on Canvas to add text notes, freehand signatures/drawings, rectangles, circles, and whiteout/redaction boxes burned directly into the exported PDF.
- **Word (.docx) ↔ PDF / JPG** — Pure-Kotlin offline OOXML engine supporting `.docx → PDF/JPG/ZIP`, `Image → .docx`, and `PDF → .docx`.

### Studio Creators, Effects & Retouch *(Offline — grouped within Studio categories)*
- **Design Maker Studio** — Mini canvas designer with Instagram Square, Story, Poster, and Banner sizes, solid/gradient backgrounds, shapes, text layers, and sticker/logo placement (PNG/JPG export).
- **GST Invoice Generator** — Itemized business invoices with automatic GST/tax calculations exported as PDF or PNG.
- **Edit Metadata (EXIF Editor)** — Edits JPEG Title, Artist, Copyright, Date, and Camera tags via `ExifInterface.saveAttributes()`.
- **Change Aspect Ratio** — Fit/Pad (solid or blurred background), Fill/Crop, and Stretch modes.
- **Motion Blur & Deep Fry** — Directional multi-tap motion blur and crispy meme deep-fry filter.
- **Beautify & Blemish Remover** — Edge-preserving skin smoothing slider plus touch spot-healing brush.

---

## Architecture & Tech Stack

- **Language:** Kotlin 100%
- **UI Framework:** Jetpack Compose + Material Design 3 + Custom `StudioVisuals` gradient theming + bundled local typography (`Plus Jakarta Sans`, `Inter`, `JetBrains Mono`, `Caveat`, `Pacifico`)
- **State Management:** MVVM (`AndroidViewModel` + `StateFlow` / `collectAsStateWithLifecycle`)
- **Local Storage:**
  - App-private file storage (`filesDir/workspace_tray/` + `tray_index.json`) for the persistent Quick Tray
  - `FileProvider` cache sharing for safe export/share URIs
  - Jetpack DataStore Preferences for Light/Dark theme persistence
- **Core Libraries:**
  - `androidx.compose.*` (BOM), `material-icons-extended`
  - `coil-compose` for smooth local image loading
  - `zxing-core` for offline QR code generation and scanning
  - `androidsvg-aar` for offline SVG vector rendering
  - `firebase-ai` (Firebase AI Logic) + `firebase-appcheck-recaptcha` / `firebase-appcheck-debug` for Gemini cloud AI features
  - `kotlinx-coroutines-android` for non-blocking background processing
  - `Robolectric` + `JUnit 4` for fast local JVM audit testing
- **Android SDK Configuration:**
  - `applicationId`: `com.aistudio.proimagestudio.vkpzqw`
  - `minSdk`: 24 | `compileSdk` / `targetSdk`: 37

---

## Privacy & Security

- Zero ads, zero analytics trackers, and zero external CDN runtime requests.
- Offline tools never transmit user images, PDFs, signatures, or documents off the device.
- No broad storage permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES`) are requested; all media flows use the Android Photo Picker and Storage Access Framework.
- AI features are secured with Firebase App Check and explicitly gated behind live connectivity checks (`NetworkMonitor`).

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Edge-to-edge host, adaptive shell, Quick Tray & hidden Developer dialog
├── ai/                                  # Firebase App Check & Gemini AI Logic repository
├── data/                                # ToolCatalog (60 tools, 15 categories), ThemePreferences, NetworkMonitor, WorkspaceTrayStore
├── engine/                              # Pure offline engines: Compression, DPI, Passport, Transform, PDF/Format,
│                                        # Docx, EcommercePdf, VideoGif, StudioCreatorPro, RetouchEffects, Metadata, QR, etc.
└── ui/
    ├── MainViewModel.kt                 # Unified state management for active tool, files, outputs, tray & AI
    ├── components/                      # StudioComponents, WorkspaceTraySheet, DeveloperProfileComponents
    ├── screens/                         # HomeScreen, ToolWorkspaceScreen + modular tool screens (tools/)
    └── theme/                           # Color, Typography, Theme, StudioVisuals (category gradients & motion)
```

---

## Developer

- **Name:** Sheshmani Singh
- **Instagram:** [@smsingh1000](https://www.instagram.com/smsingh1000/)

*(In the app, developer credits stay cleanly hidden and read-only — tap the **ProImage** logo/title in the top bar to view the developer profile and open Instagram.)*

---

## Building & Running Tests

```bash
# Run local JVM & Robolectric audit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```
