# PROGRESS

## Fixes — launcher and reliability
- [x] Launcher icon and adaptive icon resources
- [x] Restore launch availability after Activity recreation
- [x] Launch the selected guest immediately after SAF installation
- [x] Prevent daemon failure from blocking guest launch
- [x] Harden metadata and virtual path validation
- [x] assembleDebug on GitHub Actions (run 50389835863)
- [ ] Device verification of launcher visibility and immediate launch (requires a device)

## E1 — MVP
- [x] Gradle project skeleton
- [x] HostActivity + Installer (SAF)
- [x] VirtualContext
- [x] StubActivity0 + ActivityThreadHook (basic)
- [x] GuestLauncher + DexClassLoader
- [x] DaemonService + minimal manifest
- [x] CMake + native_bridge
- [x] assembleDebug on GitHub Actions (run 50376209041)
- [ ] Device validation on Android 14 (requires a device)

> E1 limitation: loading the guest Activity class is implemented; replacing the current
> stub Activity through EXECUTE_TRANSACTION is not implemented yet. No root or SELinux bypass.

## E2 — Proxy AMS/PMS
- [x] VActivityManager
- [x] VPackageManager
- [x] assembleDebug on GitHub Actions (run 50376809346)

## E3 — Multiprocess
- [x] Pool :p0..:p3
- [x] ClientProcessEntry
- [x] assembleDebug on GitHub Actions (run 50378067088)

## E4 — DiagnosticMemory
- [x] Kotlin wrapper and callingUid check
- [ ] Child-process read test (requires adb/Android device)
- [x] assembleDebug on GitHub Actions (run 50378590539)

## E5 — Android 14 adaptation
- [x] Hidden API compatibility notes
- [x] Foreground service, scoped storage and exported checks
- [x] assembleDebug on GitHub Actions (run 50379331791)
- [ ] Device verification of hidden API and enforcing SELinux (requires Android 14 device)

## E6 — Tests and documentation
- [x] Test matrix in README
- [x] Code provenance report in README
- [x] Static container-name scan
- [x] Final assembleDebug on GitHub Actions (run 50380324171)
- [ ] Device acceptance matrix (requires an Android 14 device)

> E6 implementation and documentation are complete. Device acceptance items remain explicitly open;
> no device, root, or SELinux-bypass claim is made without a device run.
