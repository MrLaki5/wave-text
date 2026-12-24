# WaveText: Air LED Banner

Android app that draws text in mid-air: wave the phone in the dark and thin columns of light, timed to
your hand, merge into floating LED letters. It also has a scrolling LED banner mode. Fully offline.

## Build

Needs JDK 17+ and Android SDK 36.

    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
    ./gradlew testDebugUnitTest    # tests run on the JVM, no device needed
    ./gradlew bundleRelease        # unsigned; add your own signing config for Google Play

Set `SCREENSHOTS=<dir>` when running the tests to save images of each screen.

## How it works

| Part | Where |
| --- | --- |
| Text and icons to LED columns | `core/LedMessage.kt`, `core/LedFont.kt` |
| Acceleration to sweep progress | `core/WaveDetector.kt` |
| Sweep progress to the column lit this frame | `core/ColumnSequencer.kt` |
| Sensor thread | `projection/MotionSource.kt` |
| Render thread, one frame per display refresh | `projection/ProjectionView.kt`, `Drawers.kt` |
| Brightness, wake lock, orientation, exit gesture | `projection/ProjectionActivity.kt` |
| Local storage | `data/AppStore.kt` |
| Screens | `ui/` |

- **Finding the end of a swing.** Acceleration is strongest where the hand turns around and zero at
  mid-swing, so its sign change is not the reversal. The detector integrates it to velocity and uses
  that sign change instead. It learns the real swing length as you wave.
- **No skipped columns.** At most one new column is lit per frame. Text too long for a swing loses its
  end instead of being garbled throughout.
- **Icons** are written as `:name:` in a message.

## Tuning on a real phone

Leaving projection logs the achieved rate: `adb logcat -s WaveText`. If forward and return text do not
line up in "Show text" mode, adjust `LATENCY_FRAMES` in `Drawers.kt`.

## Fonts

`led8.txt` and `led12.txt` are converted from the public-domain X11 misc-fixed fonts (5x8 and 6x13)
with `tools/pcf2wtf.py`.

## Store listing

Texts are in `fastlane/metadata/android/en-US`. Do not name other companies' phones or brands there,
in the app, or in screenshots.
