# Workspace Scanner: Specification

Offline Android document scanner (CamScanner-style workflow). Nothing is ever stamped on output: no watermark, no footer, no ads, no account, no network permission.

## 1. Platform and stack

| Concern | Choice |
|---|---|
| Language / UI | Kotlin 2.0, Jetpack Compose + Material 3, `AppCompatActivity` host |
| Architecture | MVVM: `ui/screens` (views) → `ui/viewmodel` (state) → `data` + `core` + `imaging` + `ocr` (model/services) |
| SDK | minSdk 26 (Android 8.0), targetSdk/compileSdk 35 |
| Camera | CameraX 1.3.4 (`Preview` + `ImageCapture`) |
| Edge detection, perspective, filters | OpenCV 4.9.0 (`org.opencv:opencv`, Maven Central) |
| OCR | ML Kit Text Recognition (bundled Latin model, offline; English + Indonesian) |
| PDF | In-house `PdfWriter` (JPEG embedded as DCT, optional invisible OCR text layer) |
| DOCX / XLSX / PPTX | In-house OOXML writers (ZIP + XML). Chosen over Apache POI, which is heavy and Android-unfriendly |
| Permissions | `CAMERA` only. Gallery uses the system picker; sharing uses `FileProvider` |
| Localization | `AppCompatDelegate.setApplicationLocales` + `res/values` (EN) + `res/values-in` (ID) + `locales_config.xml` |

## 2. Requirements → implementation

### R1 Language selector (EN / ID)
- Onboarding (`OnboardingScreen`) pre-selects the device language if supported; tapping a language applies it instantly.
- Settings → Language (`SettingsScreen`) switches at any time.
- `LocaleManager.apply()` stores the choice in `Prefs` and calls `AppCompatDelegate.setApplicationLocales()`. AppCompat recreates the activity, so every label, dialog and menu re-resolves with no restart. Persistence is by the OS (Android 13+) or `AppLocalesMetadataHolderService` (older), mirrored in `Prefs` and re-applied by `LocaleManager.restore()` at startup.
- Default names (`Scan_143012` / `Pindai_143012`, `Converted_…` / `Konversi_…`) come from `prefix_*` strings read through `LocaleManager.localizedContext()`, because the application context does not follow per-app locales before Android 13.
- Resources: `res/values/strings.xml` (EN), `res/values-in/strings.xml` (ID). Both contain identical keys (checked by script).

### R2 Scan → watermark-free PDF
1. `CaptureScreen`: CameraX preview, shutter, flash, gallery import, page counter; each shot saved to the session cache.
2. On save, `DocumentProcessor.detectCorners()` finds the paper (Canny → contours → largest convex quad; inset-rectangle fallback).
3. `EditScreen`: draggable 4-corner crop (`CropOverlay`), auto-detect, rotate ±90°, delete page, page strip, add page.
4. Filters via `DocumentProcessor.render()`: **Original**, **Magic Color** (illumination normalisation), **Grayscale**, **B&W** (adaptive threshold). Edits are non-destructive: stored per page as corners, rotation and filter.
5. Export → `SessionViewModel.exportPdf()`: perspective-warp each page at up to 2400 px, JPEG-encode (quality 60/80/92 in Settings), write a multi-page PDF. A4 or fit-to-image page size. Optional "searchable" invisible OCR text layer.

### R3 Image → Office
1. Same capture/pick/crop/filter flow (`SessionMode.CONVERT`), then `ConvertScreen`.
2. `OcrEngine` returns word boxes; `Structurer` (pure Kotlin, geometric heuristics) builds headings, paragraphs (wrapped lines re-joined) and tables (rows → cells by horizontal gaps → columns by merged x-ranges).
3. Preview shows editable paragraphs and table cells, with a "Detect tables" switch and per-block delete.
4. Output: **DOCX** (Heading style, real tables, page breaks), **XLSX** (one sheet per page; tables as cells; numbers stored numeric, e.g. `007` kept as text), **PPTX** (one slide per page; leading heading becomes title; long pages continue on extra slides), **PDF** (scan image + invisible OCR text), **TXT**.
5. After saving: share sheet / open with / done.

### R4 Folders and files
- Layout: `filesDir/Workspace/<folder>/<file>`: plain directories, no database.
- Default batch folder: `YYYY-MM-DD`; if it exists, `YYYY-MM-DD_01`, `_02`, … (`FolderNamer`). A save inside the same session reuses its batch folder.
- Save dialog: new date folder (editable name) or any existing folder, plus an editable file name.
- Home: folder list, create folder, rename/delete folder, global search over folder and file names. Folder screen: files with Open, Share, Rename (extension preserved), Move to folder, Save to Downloads (Android 10+), Delete.
- Sharing/opening uses `ACTION_SEND` / `ACTION_VIEW` chooser through `FileProvider`.

### R5 Build readiness
See `README.md`: Gradle files, dependency list, permissions, signing, CI workflow.

## 3. Package map

```
com.workspace.scanner
├─ WorkspaceApp, MainActivity
├─ core/        pure Kotlin (no Android): Model, FolderNamer, PdfWriter, Ooxml (Docx/Xlsx/Pptx), Structurer
├─ data/        Prefs, LocaleManager, WorkspaceRepository
├─ imaging/     ImageUtil (EXIF-aware decode), DocumentProcessor (OpenCV)
├─ ocr/         OcrEngine (ML Kit)
└─ ui/          AppNav, theme, components (dialogs, FileRow, CropOverlay), screens, viewmodel
```

## 4. Known limits
- No live edge-overlay in the viewfinder; edges are detected right after each capture, and are editable.
- OCR model is Latin-script only (English, Indonesian, and other Latin languages). CJK/Arabic/Devanagari need other ML Kit models.
- Table detection is geometric: skewed, borderless or multi-column-newspaper pages may need manual edits or the "Detect tables" switch off. Merged cells are not reconstructed.
- PPTX tables are exported as `a | b | c` bullet lines, not native PowerPoint tables.
- Searchable-PDF text uses Helvetica/WinAnsi, so non-Latin characters in the hidden layer become `?`. The visible page is unaffected.
- Files live in app-private storage; use "Save to Downloads" or Share to move them out. Uninstalling the app deletes them.
