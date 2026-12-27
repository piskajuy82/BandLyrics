# Сборка BandLyrics

Android требует JDK 17, Gradle 8.10.2, Android SDK 35 и Build Tools 35.0.0. Укажите SDK через ANDROID_HOME или android/local.properties. Поместите предоставленный Xiaomi SDK в `android/app/libs/xms-wearable-lib_1.4_release.aar`. Из корня проекта выполните:

```sh
gradle -p android :app:testDebugUnitTest :app:assembleDebug
```

APK появится в `android/app/build/outputs/apk/debug/`.

Для браслета используйте Node.js 20 и aiot-toolkit 2.0.5. Разместите разрешённые для разработки ключ и сертификат в `band/sign/debug/` или задайте BANDLYRICS_SIGN_ROOT относительно каталога band. В каталоге band выполните:

```sh
npm install
npm run build
```

RPK появится в `band/dist/`. Для связи требуется поддержка Interconnect конкретной комбинацией браслета, прошивки и Mi Fitness. Проверка на физическом устройстве включает сопряжение, смену трека, паузу, перемотку, жесты, восстановление связи и доступность кнопок на закруглённом экране.

[API LRCLIB](https://lrclib.net/docs) · [Android PlaybackState](https://developer.android.com/reference/android/media/session/PlaybackState)
