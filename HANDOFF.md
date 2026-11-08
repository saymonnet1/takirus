# HANDOFF — передача проекта «Такирус» в новый чат

Документ для продолжения работы в другой папке и другом чате. Содержит только
проверенные факты о текущем состоянии; история решений — в git log, планы — в
PLAN.md.

Дата: 2026-11-08.
Состояние: **1.1.5** (`versionCode 45`), ветка `main`, дерево чистое.
Новая рабочая папка: `C:\dev\takirus-android41` (клон), ветка для опытов:
`feature/min-sdk-16`.

---

## 1. Что это за проект

«Такирус» — Android-приложение: детектор движения по камере телефона, которым
управляют из Telegram через бота. Приложение работает в фоне, при движении
отправляет кадр в чат, по командам присылает фото, меняет настройки, ведёт
расписание и перезапускается.

Ключевое:

- пакет `com.takirus.app`, подпись `CN=Takirus`, `takirus-release.jks`;
- подключение только по токену бота от @BotFather, первый `/start` привязывает чат;
- по умолчанию минимальная версия Android 8.0 (API 26), `targetSdk` 34;
- UI на русском, бренд «Такирус».

## 2. Модули

| Модуль | Пакет | Роль |
|---|---|---|
| `app` | `com.takirus.app` | точка входа, `MainService`, экраны, расписание, автозапуск |
| `framework` | `com.takirus.framework` | шина сообщений, `MessageFactory`, логгер |
| `common` | `com.takirus.common` | `CommandBus`, настройки, прокси (`ProxySettings`, `ProxyEntry`), `FileStructure`, тексты справки |
| `ttelegram` | `com.takirus.ttelegram` | транспорт TDLib: авторизация бота, `BotUi` (кнопки), прокси, экраны настроек |
| `wmotiondetector` | `com.takirus.wmotiondetector` | камера, `MD`, `MDManager`, маска, команды детектора |
| `whardwareinfo` | `com.takirus.whardwareinfo` | батарея, CPU, ОЗУ, накопитель, `/info` |
| `libtd` | `org.drinkless.td.libcore` | предсобранные `libtdjni.so` (arm64-v8a, armeabi-v7a), Java-обёртка TDLib |

`wtelephony` в `settings.gradle` есть, но из сборки исключён (не зависимость);
исходники старых версий лежат в `old_*` и в `.gitignore`.

## 3. Как собрать и проверить

Требования: JDK 17, Gradle wrapper 8.4, AGP 8.1.4, Android SDK 34,
build-tools 34.0.0, NDK 27 (только если пересобирать TDLib).

```powershell
cd C:\dev\takirus-android41
.\gradlew.bat --console=plain assembleDebug
.\gradlew.bat --console=plain testDebugUnitTest
.\gradlew.bat --console=plain lintDebug
.\gradlew.bat --console=plain assembleRelease
```

Артефакт: `app/build/outputs/apk/release/takirus-1.1.5.apk`.

Тесты: `MDTest` (16), `AtParserTest`, `CommandHelpTest`, `CommandBusTest`,
`BatteryLevelsTest`, `BotLabelsTest`.

## 4. Устройство для проверок

- serial: `HIWC85JRTCTKJRH6`, Realme RMX3630, Android 14 (API 34).
- adb часто отваливается; помогает повторная попытка и `--no-streaming`.
- Журнал: `/sdcard/Android/data/com.takirus.app/files/takirus/logs/motion.log`.
- Фото: публичный альбом `Pictures/Takirus` (API 29+ через MediaStore).

## 5. Где что искать в коде

- команды: `common/src/main/java/com/takirus/common/commands/CommandBus.java`,
  тексты — `CommandHelp.java`;
- транспорт и кнопки:
  `ttelegram/.../transport/TelegramTransport.java`,
  `ttelegram/.../transport/BotUi.java`,
  `ttelegram/.../transport/BotLabels.java`;
- служба и запуск: `app/.../MainService.java`, `StarterApp.java`,
  `AppRestart.java`, `AutostartJobService.java`, `BootReceiver.java`;
- расписание: `app/.../schedule/` (`Scheduler`, `ScheduleStore`, `AtParser`);
- камера и детектор: `wmotiondetector/.../Detector/` (`MD`, `MDManager`,
  `SurfaceViewExt`, `Torch`, `GridMask`, `MaskOverlay`);
- фото: `common/.../FileStructure.java` (`savePhotoToPublic`);
- прокси: `common/.../proxy/`, `ttelegram/.../SettingsActivity.java`;
- `/info`: `whardwareinfo/.../DeviceUsage.java`, `HardwareCommands.java`.

## 6. Главная задача новой ветки: понизить minSdk

### Что известно точно

1. Текущий `minSdkVersion 26` задан во всех модулях: `app/build.gradle:24`,
   остальные — `build.gradle:8-9`.
2. **TDLib собран под API 26.** Проверено на
   `libtd/src/main/libs/arm64-v8a/libtdjni.so`:

   ```powershell
   $readelf = "C:\Users\andre\AppData\Local\Android\Sdk\ndk\27.0.12077973\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-readelf.exe"
   & $readelf -n libtd\src\main\libs\arm64-v8a\libtdjni.so
   ```

   В `.note.android.ident` первые байты `1a 00 00 00` = 26. Значит, на API 16 эта
   библиотека не загрузится; нужна пересборка TDLib под нужную платформу.

### Блокеры для API 16 (Android 4.1)

| Место | Проблема | Что делать |
|---|---|---|
| `libtdjni.so` | ELF-платформа 26 | пересобрать TDLib и OpenSSL под API 16/21, обе ABI |
| `Torch.java` | `CameraManager`, `CameraCharacteristics` — API 21+ | ветка API 21+ оставить, для старых добавить `Camera.open()` + `FLASH_MODE_TORCH` |
| `AutostartJobService.java` | `JobScheduler` — API 21+ | для API < 21 `AlarmManager` |
| `FileStructure.savePhotoToPublic` | для API < 29 нужен `WRITE_EXTERNAL_STORAGE`; рантайм-запрос только 23+ | разрешение в манифест и запрос на 23–28, на 16–22 — установочное |
| `MainService`, `StarterApp` | `startForegroundService` — API 26+ | уже под охраной `SDK_INT`, проверить на 16 |
| AGP 8.1.4 / AndroidX | нижняя граница AGP и библиотек | проверить фактический минимум; при необходимости отдельная конфигурация, но без откатов, ломающих API 34 |
| TDLib 1.8.69 | C++14/17, возможны символы libc только с 21+ | это главный риск: если не заведётся на 16, честно зафиксировать API 21 |

### Точки решения (Go/No-Go)

- **G1.** Собрали TDLib под API 16/21, ELF-заметка соответствует, библиотека
  инициализируется на эмуляторе. Если нет — API 16 закрываем, откатываемся на 21.
- **G2.** Собрали APK с `minSdkVersion 16`, ставится и запускается на эмуляторе
  API 16/21, доходит до экрана Telegram без падения.
- **G3.** Полный прогон на Android 14 без регрессий (см. критерии).

### Правила правок

- Добавлять ветки `Build.VERSION.SDK_INT`, **не переписывать** существующие
  ветки для API 26/29/34.
- `targetSdk` оставить 34: от него зависит поведение на новых системах.
- Не откатывать AndroidX и AGP без нужды: `appcompat 1.6.1` и `multidex 2.0.1`
  уже поддерживают старые API.
- Не менять подпись и `applicationId`: иначе обновление поверх 1.1.5 сломается.
- Все новые развилки покрывать комментарием с версией API и причиной.

## 7. Что нельзя ломать

- `feature/min-sdk-16` не мержится в `main` до прохождения G3.
- Рабочая папка `newdetect` (OneDrive) и ветка `main` — эталон 1.1.5.
- Секреты: `keystore.properties`, `*.jks`, `local.properties` не коммитить.
- Приватность: в скриншотах и логах не должно быть адресов прокси, токенов и
  переписки.

## 8. Критерии приёмки

1. `assembleDebug testDebugUnitTest lintDebug` зелёные.
2. APK ставится на эмулятор API 16 (или 21) и на Android 14.
3. На старом API: запуск, детекция, фото по запросу, команды бота работают.
4. На Android 14: установка поверх 1.1.5, сохранение привязки чата, детекция,
   `/photo`, `/photoflash`, маска, прокси, `/restart`, кнопки в чате — без
   регрессий.
5. Версия поднята (например, 1.2.0 / 46), `RELEASE.md` и `PLAN.md` обновлены.

## 9. Особенности окружения

- PowerShell: не использовать многострочные `.Replace` с `\n`; файлы писать в
  UTF-8 без BOM; кириллица в пути ломает некоторые инструменты (в новой папке
  `C:\dev\` этой проблемы нет).
- `.replace`/`-replace` в PowerShell — разные вещи; для правок лучше `edit`/`read`.
- adb-операции иногда требуют повтора; установка больших APK — `--no-streaming`.
- Логи и вывод консоли могут показывать кириллицу как mojibake — проверять файлы
  через `read`, а не по консоли.

## 10. Первые шаги в новом чате

1. Прочитать этот файл и `PLAN.md`.
2. `git log --oneline -20`, `git status`.
3. `git tag v1.1.5-baseline` (если ещё нет), `git checkout -b feature/min-sdk-16`.
4. Прогнать базовую сборку без правок.
5. Выполнить G1 из раздела 6 и записать результат в `PLAN.md`.
