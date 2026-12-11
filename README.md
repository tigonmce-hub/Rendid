# Rendid

Existing Android project, kept in the same repository and package.

## Current safety baseline
- App display name: Rendid.
- Games are selected from installed launchable apps; no manual package field.
- Removed the old 75% `wm size` action. The app must not change DPI, display density, or global resolution.
- "Papelão Extremo" means a block/pixel texture effect. It is not a DPI or display-scaling feature.
- Texture effects depend on OEM graphics components and per-game support. Unsupported devices must show unavailable rather than a fake switch.
- Catalog controls are visibly marked as not implemented until each has a real, tested action. They do not claim to optimize the device.
- Shizuku permission is requested only when not already granted.

## Graphics limitations
Android restricts loading external GLES layers into third-party release apps. Shizuku does not universally bypass those restrictions.

## Build
JDK 17, Android SDK 35, Gradle 8.9: `gradle assembleDebug`.
