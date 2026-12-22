# Excoda (https://excoda.app)

A gesture-controlled sheet music viewer for Android tablets, supporting guitar tablature (GPX/GP), MusicXML, and PDF files.
Open files, annotate, and use face gestures completely offline.

## Overview

Excoda is an Android application designed to make reading tablature and sheet music more efficient.  
Built with a focus on tablets, it allows musicians to turn pages using facial gestures while keeping their hands on their instrument.

The app supports guitar tablature formats (GPX/GP) and MusicXML through AlphaTab integration, as well as standard PDF files.  
Both viewers support freehand annotations.  
Files can be synchronized from a computer over SMB.

[Registra](https://github.com/appexcoda/registra) is an optional companion REST API server for accessing your sheet music library and tabs. When configured, it also enables viewing MuseScore (MSCZ) files in Excoda.

No tracking or analytics are performed. Face detection runs entirely on-device. Voice recognition also runs entirely on-device and is available in English. MediaPipe (used for face-gesture detection) has its own telemetry, which is explained later.

## Key Features

### Gesture Control

Control page turns without touching your device.

Available gestures:

* **Mouth right / left** - Move your closed lips to the right or left.
* **Right eyebrow up / Left eyebrow up** - Raise one eyebrow.
* **Smile** - A smile.
* **Head nod** - A nod (Normal or Strict types).

Forward and backward gestures are independently configurable.  

* **Auto-enable gestures** - Open the camera automatically when a file is opened.
* **Show camera preview** - Display a transparent camera overlay to help with positioning.

A face-tracking indicator shows when gestures are active.  
Long-press the screen to hide the controls.

#### Hardware Acceleration

A **Hardware acceleration** setting is available under the Gestures tab in Global Settings.  

* **GPU (Auto with CPU fallback)** - Default. Tries GPU first, falls back to CPU if GPU initialization fails.
* **CPU only** - Forces CPU-only processing.
* **GPU only** - Forces GPU-only processing.

### Voice Control

Turn pages with your voice. Say **next** or **back**.

* **On-device recognition**: Speech runs on the device. English only.
* **Toggle**: Voice button on the reader toolbar. Available in both viewers.
* **First use**: A consent dialog and the microphone permission. After that, Android may download the on-device speech recognition model.
* **Unsupported devices**: The control is disabled without on-device speech recognition.
* **Suppressed**: Commands are ignored during annotation mode and playback.

### Playback & Looping

* **Play/Pause**
* **Playback speed**: Select 25%, 50%, 75%, or 100% from the toolbar.
* **Looping**: Set loop ranges with start and end measures. To loop a single bar, enter its number in the start field.
* **Count-in**: Plays one measure of ticks at the current tempo before playback starts.
* **Metronome**: Clicks along with playback while the toggle is on.

### Per-File Settings

Settings for GP/GPX, MusicXML, and MSCZ files are stored individually for each file, allowing customized configurations:

* Stave profiles (auto, tab, score, and mixed layouts)
* Scale and stretch adjustments
* Bars per system (automatic or manual)
* Tab rhythm display modes
* Notation element visibility (tempo, tuning, chord diagrams, dynamics, lyrics, and more)
* Instrument track selection in multitrack files

### Landscape Dual-Page Mode

Both the AlphaTab and PDF viewers display two pages side by side when the device is rotated to landscape orientation.

* **Page turn** (PDF): A setting chooses whether a turn moves one page or the whole spread.

### PDF Support

View standard PDF sheet music with the same gesture controls, plus freehand drawings, highlights, and adjustable page layouts. In landscape mode, two pages are displayed side by side as a single spread.

#### Page Crop

Crop pages to their content.

* **Auto crop**: Detects the content of the page and draws the rectangle.
* **Auto all**: Crops every page of the document. Pages it cannot read are reported.
* **Manual**: Drag the rectangle yourself.
* **Apply all**: Copies the crop of the current page to every page.
* **Reset**: Removes the crop of the current page.
* **Reset all**: Removes every crop.

The crop is a per-page view setting. The file never changes.

### Annotations

Both the AlphaTab and PDF viewers support freehand annotations.

* **Tools**: Pencil (opaque) and Highlighter (translucent), each with its own color and size. An six-color palette is available.
* **Text notes (PDF)**: Tap the Text tool in the annotation toolbar and type on the page.
* **Toolbar**: Color, brush, size, select, clear, and close.
* **Edit vs. Hide**: Two independent toggles on the main toolbar. Edit enters draw/select mode. Hide toggles annotation visibility without leaving the current mode.
* **Select**: Selecting a stroke shows a floating red delete button.
* **Bulk delete**: Clear removes strokes on the current view or page. Strip all removes every annotation in the document.

> [!IMPORTANT]  
> In AlphaTab, this feature is experimental.  
> Any stave profile or device orientation can be used for annotations, but for better results it should remain consistent within a file.    
> Switching profiles or device orientation may cause strokes to be misplaced.

### Touch Gestures

**AlphaTab viewer**

* Long-press to hide or show the reader controls.
* Horizontal swipe to turn pages.
* Zoom is controlled through the scale setting (no pinch zoom).
* In annotation mode, swipe gestures are replaced by drawing and selection gestures.
* During playback, manual page navigation is disabled - pages follow the playback cursor automatically.

**PDF viewer**

* Long-press to hide or show the reader controls.
* Vertical swipes turn pages.
* Double-tap to zoom into the tapped point at twice the fit, and again to reset the zoom to the fit mode.

### Search

Search your files by name from the main screen. Results are grouped by tab.

### Folder Synchronization

Keep your tablet files synchronized with your computer:

* Protocol: SMB
* Direction: One-way synchronization from computer to tablet

### Registra Integration

Optional companion REST API server for managing your sheet music library and tabs:

* Self-hosted solution with API key authentication
* Works with your existing folder layout
* Quick setup via QR code scanning from your Registra server
* Smart search by text, artist, or title with fuzzy matching
* Upload new files to your collection
* Download files to your device
* Support for self-signed SSL certificates through TOFU (Trust On First Use) certificate pinning
* Automatic MuseScore (MSCZ) conversion to MusicXML through the Registra API for viewing in AlphaTab

## Privacy

This app performs no tracking or telemetry. The only telemetry involved comes from MediaPipe's built-in components.

Your music files, annotations, and usage patterns are never collected or transmitted.

The [Registra](https://github.com/appexcoda/registra) feature is optional and connects only to servers that you explicitly configure.

## MediaPipe Telemetry

MediaPipe's Android components send limited diagnostic telemetry to Google.

No images, video, or gesture data are transmitted.

This telemetry describes how the library itself performs, not the content that this app processes.

More information about the collected telemetry can be found in the [MediaPipe Terms of Service](https://ai.google.dev/edge/mediapipe/legal/tos).

## Gesture Control Disclaimer

**Gesture detection is experimental and inherently unreliable.**

Face gesture recognition depends on multiple factors:

* Lighting conditions
* Camera quality and positioning
* Device performance
* Individual facial features and movements
* Environmental interference

**Do not rely on gesture controls during time-critical or professional performances.** Detection may fail, trigger false positives, or stop working unexpectedly.

## Developed and tested on:

* TCL NXTPAPER 14
* Samsung Galaxy Tab A8 10.5"

> [!IMPORTANT]  
> This repository is a periodically published snapshot, not the primary development repository.  
> Development happens elsewhere, and changes are published here periodically.  
> Pull requests cannot be merged.  
> If you have an idea, bug report, or proposed fix, please open an issue instead.

## License

Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License.

You may obtain a copy of the License at:

```
http://www.apache.org/licenses/LICENSE-2.0
```

Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language governing permissions and limitations under the License.
