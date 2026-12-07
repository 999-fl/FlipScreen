# Copilot instructions — FlipScreen

## Product objective
Build a fast, simple, polished cover-screen launcher for the Samsung Galaxy Z Flip4 (SM-F721B), targeting Android 16 / One UI 8. The phone must be genuinely usable while folded, without root, ads, or requiring the user to open the phone.

## Required experience
- Cover home is the default view and feels like a compact normal Android home screen.
- Swipe up from home to open a full app drawer; swipe down/back returns home.
- Favourites are visible immediately on home, can be added from the app list, removed with a clear long-press or edit interaction, and persist across restarts.
- Apps launch normally on the cover display; do not create fake previews or substitute web views.
- UI must be responsive on the Flip4 cover display, with sensible spacing, readable labels, and no clipped controls.
- Keep navigation simple: no endless scrolling through settings and no unnecessary screens.
- Root-free, ad-free. Do not add analytics, trackers, or telemetry.

## Engineering priorities
1. First inspect the entire existing project and its current Gradle/Android configuration. Preserve upstream licensing and attribution.
2. Make the app compile on GitHub Actions using JDK 17 (or another compatible supported JDK), Android SDK and the existing Gradle wrapper. Do not randomly downgrade compileSdk/targetSdk or remove dependencies to silence errors.
3. Implement the cover home/app drawer flow robustly. Avoid blocking the main thread for package/icon loading; use lifecycle-aware work and caching.
4. Handle app install/uninstall/update broadcasts and refresh the app list safely.
5. Ensure Android back returns from the app drawer to home before exiting the cover experience.
6. Make swipe gestures work without breaking RecyclerView/ViewPager2 scrolling or taps.
7. Add accessible labels, touch targets, empty states, and clear add/remove-favourite feedback.
8. Test resource references, manifest declarations, permissions, package visibility, and all changed Kotlin/XML files.

## Device and constraints
- Device: Samsung Galaxy Z Flip4, model SM-F721B.
- User reports Android 16 / One UI 8.
- User is often away from their computer. Use GitHub Actions for builds and attach APKs as workflow artifacts; do not require a local Fedora session.
- No physical device/ADB is guaranteed. Clearly distinguish CI build success from real-device validation.

## Working method
- Work directly in this repository. Do not overwrite unrelated user work.
- Make focused commits on a feature branch and open a pull request to main.
- Run the full debug build and tests available in CI. Inspect failures and fix them; do not claim success without a green run and an artifact.
- Report exact commit/PR, build result, artifact name, and any remaining device-only checks.
- Do not stop after writing a plan: implement the highest-priority fixes and verify them.

## Known historical issues to investigate
- Earlier local build failed before Kotlin compilation because the workstation had an incomplete Java 25 installation (missing jlink). CI should use a complete supported JDK and avoid this machine-specific issue.
- Potential UI risks: synchronous icon loading, date only refreshing once, back navigation, gesture conflicts with nested scrolling, add-mode selection feedback, and stale view IDs/references after layout changes.
- Favourite drag reordering was not implemented; only add/remove persistence was previously described. Do not claim drag sorting exists unless implemented and tested.

## Scope discipline
Do not rewrite the entire app or change the application ID without a concrete technical reason. Preserve existing app functionality unless it conflicts with the stated folded-cover-screen goal.
