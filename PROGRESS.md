# PROGRESS

## E1 — MVP
- [x] Gradle project skeleton
- [x] HostActivity + Installer (SAF)
- [x] VirtualContext
- [x] StubActivity0 + ActivityThreadHook (basic)
- [x] GuestLauncher + DexClassLoader
- [x] DaemonService + minimal manifest
- [x] CMake + native_bridge
- [ ] assembleDebug on GitHub Actions (waiting for first run)
- [ ] Device validation on Android 14 (requires a device)

## E2 — Proxy AMS/PMS
- [ ] VActivityManager
- [ ] VPackageManager

## E3 — Multiprocess
- [ ] Pool :p0..:p3
- [ ] ClientProcessEntry

## E4 — DiagnosticMemory
- [ ] Kotlin wrapper and callingUid check
- [ ] Child-process read test

## E5 — Android 14 adaptation
- [ ] Hidden API compatibility notes
- [ ] Foreground service, scoped storage and exported checks

## E6 — Tests and documentation
- [ ] Test matrix
- [ ] Code provenance report
