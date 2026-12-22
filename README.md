NothingiOSLauncher

An Apple Human Interface Guidelines–faithful iOS 26/27 launcher and system interface suite built from scratch in Kotlin for Android 10–15 (minSdk 29, compileSdk 34, targetSdk 34). Engineered and tested on Nothing Phone (1) running Android 15 (top-left punch-hole, 120Hz OLED, linear X-axis haptics), while automatically adapting to any Android phone's hardware camera cutout geometry.

Zero ads, zero emojis in UI chrome (monochrome SF-Symbol–style vector drawables throughout), zero default Material switches or gray Android dialogs, and 120Hz spring physics with GPU-accelerated Liquid Glass blur.

Features

Home Screen, Dock & App Library

Curated 1-Page Home Screen + App Library: Defaults to a clean 12-app Home Screen while organizing all remaining installed apps into the categorized App Library (swipe left from the Home Screen).

Add / Remove from Home Screen: Long-press any app for a frosted-glass iOS Haptic Touch menu to add/remove apps from the Home Screen without uninstalling, lock apps behind biometrics, hide apps in the private vault, or enter Jiggle Mode.

Full-Bleed iOS Squircles: SquircleHelper unwraps Android/Nothing OS circular AdaptiveIconDrawable masks into edge-to-edge bitmaps clipped to Apple's 22.5% continuous squircle radius.

Swappable iOS Widgets: Long-press either top widget slot to swap between Calendar, Batteries Ring, Analog Clock, and Now Playing.

Liquid Glass Dock & Spotlight Search: Translucent floating dock with adjustable Liquid Glass opacity and swipe-down Spotlight app search.

Frosted App Library Folders: Tapping any category folder opens a rounded frosted-glass icon grid (tap to launch, long-press to Add to Home Screen).

Auto-Adapting Dynamic Island

Hardware Cutout Detection (CutoutDetector): Reads Android's DisplayCutout insets at runtime and automatically anchors the OLED-black Dynamic Island to top-left, top-center, or top-right punch-holes (or centered on bezel/pop-up devices).

Minimal Live Surface: Displays Now Playing album art, animated 4-bar audio equalizer (AudioWaveView), and live alert banners—expanding smoothly on tap for media controls without status-bar clutter.

System-Wide Overlay: Optional Android 15–hardened FOREGROUND_SERVICE_TYPE_SPECIAL_USE overlay (DynamicIslandOverlayService) to persist the Dynamic Island across other apps.

Control Center & Notification Center

iOS Control Center: Swipe down from the top-right third of the screen (or tap the top-right status cluster) for GPU-blurred 2×2 Connectivity, 2×2 Media, Focus (wired to Android DND policy), StandBy, Always-On Display, custom vertical glass Brightness and Volume sliders (IosVerticalSlider), Flashlight, Camera, Wallpapers, Lock Screen, Power Sheet, and Settings.

AirDrop via LocalSend v2: Built-in AirDropEngine implementing LocalSend v2 multicast discovery (224.0.0.167:53317) and local Wi-Fi file transfer.

iOS Notification Center: Swipe down from the top-left third of the screen to view live Android notifications (WhatsApp, messages, alerts) rendered as native iOS notification cards with squircle app icons, relative timestamps, tap-to-open PendingIntent, and one-tap Clear.

Lock Screen, Passcode, Always-On & StandBy

Customizable iOS Lock Screen: Multi-profile Lock Screen Gallery (long-press to customize), 6 bundled SF/editorial clock fonts, adaptive clock size slider, Liquid Glass clock toggle, 3D accelerometer depth parallax, circular frosted Flashlight & Camera buttons, and swipe-left Camera launch.

iPhone Passcode & Biometric Unlock: Borderless frosted circular keypad with centered SF Light digits, 6 animated dots with shake-on-error feedback, Emergency Dialer shortcut, hardware Fingerprint/Face unlock, and KeyguardManager.requestDismissKeyguard() for seamless unlock without flashing the stock OS lock screen.

Always-On Display (AlwaysOnActivity): Pure OLED black or dimmed wallpaper mode with thin clock, battery, notification indicator, low-power brightness, and periodic pixel-shift burn-in protection.

StandBy Mode (StandByActivity): Landscape charging dock display with Night Red mode, clock styles, Focus status, and media controls.

Additional Native System Interfaces

Left-Edge iOS Volume HUD: Intercepts physical Volume Up/Down keys on the Home Screen and slides in a vertical frosted glass volume pill that auto-fades after 1.6s.

iOS Power & Quick Actions Sheet: Frosted full-screen overlay for Lock Screen, Always-On Display, and StandBy.

iOS Camera & Gallery (IosCameraActivity, IosGalleryActivity): CameraX-powered viewfinder with circular shutter ring, zoom pills, mode selector, flash toggle, and integrated gallery viewer.

Visual Wallpaper Studio (IosWallpaperStudioActivity): 6 bundled 1080×2400 micro-dithered studio wallpapers, custom photo import, live Lock/Home preview toggle, and Home Screen blur toggle.

Grouped iOS Settings (IosSettingsActivity): Apple-style dark grouped lists, custom green #30D158 capsule toggles (IosToggleSwitch), colorful squircle SF badges, live permission status checks, Icon Appearance (Light, Dark, Clear, Tinted), Face ID & Passcode setup, Double Back Tap shortcut assignment, Background Sounds, and biometric Hidden Apps Vault.

Architecture

app/src/main/java/com/aum/nothingioslauncher/
├── camera/
│   ├── CameraImageProcessor.kt
│   ├── FocusOverlayView.kt
│   ├── IosCameraActivity.kt
│   └── IosGalleryActivity.kt
├── core/hardware/
│   ├── AmbientSoundEngine.kt
│   ├── BackTapDetector.kt
│   ├── HardwareAccelerator.kt
│   └── IosThemeEngine.kt
├── home/
│   ├── AirDropEngine.kt
│   ├── AppGridAdapter.kt
│   ├── AppInfo.kt
│   ├── AppLibraryAdapter.kt
│   ├── IosSettingsActivity.kt
│   ├── MainActivity.kt
│   └── PageAdapter.kt
├── island/
│   ├── CutoutDetector.kt
│   ├── DynamicIslandNotificationService.kt
│   ├── DynamicIslandOverlayService.kt
│   └── IslandStateBus.kt
├── lockscreen/
│   ├── AlwaysOnActivity.kt
│   ├── IosLockScreenActivity.kt
│   ├── LockScreenStore.kt
│   └── LockScreenWakeService.kt
├── standby/
│   └── StandByActivity.kt
├── ui/
│   ├── AudioWaveView.kt
│   ├── IosBatteryRingView.kt
│   ├── IosClockWidgetView.kt
│   ├── IosToggleSwitch.kt
│   ├── IosVerticalSlider.kt
│   └── SquircleHelper.kt
└── wallpapers/
    ├── IosWallpaperStudioActivity.kt
    └── WallpaperEngine.kt


Requirements & Building from Source

Android SDK: API 34 (compileSdk 34, targetSdk 34, minSdk 29)

Gradle: 8.4

JDK: 17

Target OS: Android 10 through Android 15

Build Debug APK

./gradlew assembleDebug


The compiled APK is generated at:

app/build/outputs/apk/debug/app-debug.apk


Install via ADB

adb install -r app/build/outputs/apk/debug/app-debug.apk


First-Run Setup

Open Settings (via Control Center or long-pressing any app → Launcher Settings) and grant the optional Android permissions under App Settings & Permissions for full functionality:

Default Home App — Sets NothingiOSLauncher as your primary launcher.

Notification Access — Feeds live Android notifications and Now Playing metadata into the iOS Notification Center, Lock Screen, and Dynamic Island.

Display Over Other Apps — Required only if you enable the System-Wide Dynamic Island overlay.

Do Not Disturb Access — Connects iOS Focus modes directly to Android's system DND filter.

Modify System Settings — Allows the Control Center Brightness slider to update system screen brightness directly.

Android 15 Platform Notes (Non-Root)

Without root or system-app privileges, Android 15 enforces strict SystemUI boundaries:

Swiping down from the physical top screen bezel is always intercepted by Android's SystemUI to pull down the stock notification shade. Inside the launcher, swipe down anywhere in the top third of the screen (left for iOS Notification Center, right for iOS Control Center) or tap the top-right status cluster to avoid triggering the stock shade.

The iOS Lock Screen renders over Android's keyguard (setShowWhenLocked) and calls KeyguardManager.requestDismissKeyguard() on unlock; for the cleanest single-unlock experience, Android's stock lock screen security can be paired with biometric unlock or simplified in Android Security settings.

The Action Button setting maps to Double Back Tap (accelerometer-based double tap on the back glass) on devices without a dedicated physical action key.

License

Copyright © 2026 Aum Sampat. All rights reserved.
