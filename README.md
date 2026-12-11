# RAIKIRI X

Android Kotlin project inspired by the Raikiri PRO 1.4 feature categories shown in the user's screenshots.

## Initial implementation
- Native Android app and Shizuku permission integration.
- Manual selected-game package field.
- Experimental 75% Android logical display-size override and reset.
- PRO-inspired catalog with persistent preference toggles.
- GitHub Actions debug APK workflow.

## Technical limits
The PAPELÃO prototype uses Android `wm size`, which changes the logical display for the whole device while active. It does not change internal game textures/shaders or inject OpenGL into apps. Per-game automatic detection/restoration is not yet implemented. Shizuku does not grant universal control over GPU clocks, thermal governors, game internals, or OpenGL drivers. Catalog switches are preferences only until a supported action is implemented and tested; they are not represented as completed optimizations.

## Build
Run `gradle assembleDebug` with JDK 17 and Android SDK installed.
