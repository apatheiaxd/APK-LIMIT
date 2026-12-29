# Build status — v0.8.1-integration

- Source version: 0.8.1-integration (versionCode 10).
- Local source checks: PASS (14 standalone Java assertions, 5 XML files parsed, static permission/integration checks).
- Unit test source added: ForegroundEventDeduplicatorTest (5 tests).
- Android Gradle build: NOT RUN in this environment (Gradle and Android SDK unavailable).
- GitHub Actions: workflow updated, but NOT triggered or verified.
- Device test: NOT RUN.
- GitHub push: NOT PERFORMED.
- Gradle Wrapper: NOT ADDED; wrapper JAR could not be obtained in the offline execution environment.

The workflow uses Gradle 8.13.2 via gradle/actions/setup-gradle and runs clean, unit tests, lintDebug, and APK assembly.
