<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/32a4b697-c24b-4b80-bacf-165d1071f237

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

## Open the correct Gradle project

Open the `Amessage_panel_bazzar` directory itself in Android Studio. It is the directory that contains `settings.gradle.kts`, `build.gradle.kts`, and the `gradle/wrapper` folder. Do not open the parent `Amessage_android_source` directory or the separate `cpanel-admin-panel` folder.

## Dependency and Gradle downloads

The project includes the Myket Maven mirror (`https://maven.myket.ir/`) in both plugin and dependency repositories, while keeping Google Maven, Maven Central, and JitPack as fallbacks. The Gradle Wrapper distribution URL also uses Myket's wrapper mirror. If Myket is unavailable on a network, change the wrapper `distributionUrl` in `gradle/wrapper/gradle-wrapper.properties` back to `https://services.gradle.org/distributions/gradle-9.3.1-bin.zip` and keep the standard repositories in `settings.gradle.kts` enabled.
