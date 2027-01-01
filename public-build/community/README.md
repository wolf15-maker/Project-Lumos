# Project Lumos Rust013 Community — experimental ARM64

Android 13+ (ARM64, Vulkan). Package: org.projectlumos.community.rust013.
Separate installation: does not replace or use the saves/cache of the developer's installed Lumos. Test signing key differs from the installed experimental APK.

This public build contains a source-built generic host, the corresponding JNI launcher, and the Rust013 lifecycle integration. The approved seven default settings are applied to a local session. No games, ROMs, firmware, keys, game profiles, game-derived shader tables, proprietary driver, or game-specific assets are bundled. The generic host is compiled with an original zero-ID fixture only. No title compatibility or performance equivalence to the previous installed APK is claimed.

## Usage

- Vulkan selftest: opens a separate runtime process.
- Local import: choose a ZIP containing the `pack/` directory of an already prepared, compatible, authorized program and its own `romfs/` directory. Required envelope files: `pack/pack.tsv`, `pack/profile.bin`, and `romfs/`. Optional generic profile support files: `pack/profile.seed`, `pack/profile.pairs`, `pack/profile.programs`. The profile schema and prepared program must match the pinned generic host; structural validation is not compatibility validation.
- This app does not generate prepared packs, extract ROMs, translate proprietary game content, or provide game-specific patches. Import and execute only material you created or have permission to use. A package may contain native code; never run untrusted packs.
- Imported content and saves remain in the app's private storage. No network or broad storage permission is requested. Save inside the program before choosing Encerrar.
- FPS and the Rust lifecycle counters appear only when valid frame telemetry is available. Physical controller input is experimental; touch controls, save import, custom drivers, and the old app's setup workflow are not included.
- The app is a prerelease; the build and importer tests are automated, but actual program execution, frame rate, and controller compatibility require device validation. The developer's old working APK remains private.

## Source and licenses

Original Community changes: GPL-3.0-or-later. Third-party notices preserved in the APK's assets/legal and corresponding source bundle. The public source bundle includes the pinned source-only host, applied overlays, Rust crate, original launcher, verified dependency source archives and build recipe. Upstream commit: 3b3805f29b14a73b9a6439ebe146bc70f9886d0b. Source and APK are tied by the release commit and SHA256SUMS.
