# Такирус (Takirus)

Инструкция для пользователя и страница раздачи: [RELEASE.md](RELEASE.md).

Android-приложение: детектор движения по камере. Держит поток кадров через `Camera1`
в foreground-сервисе, сравнивает кадры по яркостной сетке и при срабатывании сохраняет
кадр и отправляет его в Telegram, после чего удаляет. Работает при выключенном экране (частичный wake lock).

Модуль всего один — `wmotiondetector`; каркас (`IModule`, `ModuleManager`) рассчитан на
несколько модулей, но транспорт (отправка фото/текста/звонки) из этой сборки намеренно
вырезан: результат остаётся только на устройстве.

> **Важно.** Приложение снимает людей без их участия, стартует при загрузке и работает
> в фоне. В большинстве юрисдикций это регулируется законом о персональных данных, а
> Google Play такую функциональность не пропускает. Для личного использования — только
> на своих устройствах и в местах, где вы вправе вести съёмку.

## Сборка

Требуется JDK 17 и Android SDK с platform 34 (путь задаётся в `local.properties`).

```bash
./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # юнит-тесты алгоритма детекции
./gradlew lintDebug              # статический анализ
```

На Windows: `gradlew.bat assembleDebug`.

Если после правок Gradle пишет `UP-TO-DATE`, а в APK явно старый код (встречается
на каталогах, которые синхронизирует OneDrive), удалите `app/build/outputs/apk` или
запустите `gradlew assembleDebug --rerun-tasks`.

### Путь с кириллицей

Проект лежит в `OneDrive\Документы\...`, из-за чего в `gradle.properties` есть две
неочевидные строки:

- `android.overridePathCheck=true` — без него AGP отказывается конфигурировать проект
  («Your project path contains non-ASCII characters»);
- в `org.gradle.jvmargs` **намеренно нет** `-Dfile.encoding=UTF-8`: Gradle передаёт
  classpath тестового воркера через args-файл, а JDK 17 читает его в системной кодировке.
  Если демон пишет UTF-8, `gradlew testDebugUnitTest` падает с `ClassNotFoundException`
  на классе из каталога с кириллицей (проверено: в ASCII-пути те же тесты проходят).

Оба обхода исчезают при переезде в обычный ASCII-путь вне OneDrive — это рекомендуемый
вариант, если планируется CI.

Установка:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Как работает

Запуск:

- лаунчер → `StarterApp` (проверка и запрос прав) → `MainService` + `MainActivity`;
- `BOOT_COMPLETED` → `BootReceiver` (только если права уже выданы) → `MainService`.

Дальше:

```
MainService (foreground, тип camera)
        │
   ModuleManager
        │
   wmotiondetector.Module
        │
   MDManager ── timer / frame callback
        │
   SurfaceViewExt (Camera1 + SurfaceTexture)
        │
   MD.chkImg(NV21) ── delta
        │
   SendPhoto ──> MediaStore (Pictures/dozor)
```

Окно приложения открывает лаунчер или нажатие на уведомление — сервис сам
Activity не запускает (с Android 10 это запрещено).

Разрешения: `CAMERA`, `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_CAMERA`, `WAKE_LOCK`,
`POST_NOTIFICATIONS`, на API 26–28 ещё `WRITE_EXTERNAL_STORAGE`. Интернет не запрашивается.

Алгоритм: кадр Y-плоскости сжимается в сетку 40×40, каждая ячейка квантуется в
«белее/темнее/шум» относительно средней яркости кадра, `delta` — число изменившихся
ячеек. Срабатывание: `delta >= DELTA` два кадра подряд, не чаще `MIN_SAVE_INTERVAL_SEC`.

## Состояния: модуль и детекция

Это разные вещи, и путать их нельзя:

- **Модуль** создаётся при старте службы и живёт до её остановки. Чекбокс в общем
  списке выключает модуль целиком (камера и таймеры освобождаются), но строка
  остаётся на месте и модуль можно включить обратно — настройки модуля при этом
  не теряются. Так будущий модуль транспорта сможет управлять модулем независимо
  от того, идёт детекция или нет.
- **Детекция** включается и выключается кнопкой в настройках модуля. При
  выключении камера освобождается (индикатор гаснет, батарея не тратится), но
  менеджер детектора и параметры камеры остаются живыми — включение обратно
  поднимает камеру с теми же настройками.
- Главный экран показывает фактическое состояние: `Детекция включена · порог N · камера back`.


## Модули

| Модуль | Код | Что делает | Команды |
|---|---|---|---|
| `wmotiondetector` | `wmd` | детектор движения, фото в чат | `/info`, `/start`, `/stop`, `/turn`, `/get|set delta`, `/get|set camera`, `/get|set size`, `/get|set angle`, `/photo`, `/get log`, `/help` |
| `ttelegram` | `ttm` | транспорт Telegram (userbot на TDLib) | — (доставляет команды и ответы) |
| `whardwareinfo` | `whi` | батарея, CPU, сеть | `/info` (общая), `/set notify power on|off`, `/set notify connection on|off` |
| `wtelephony` | `tph` | SMS-команды, пересылка SMS, прокси по SMS | `/get proxy`, `/set proxy on|off`, `/info` |

Команды приходят из чата Telegram текстом и не имеют префиксов модулей. `info` —
общая: на неё по очереди отвечают все модули, у которых она есть (детектор, затем
hardware), поэтому ответ приходит несколькими сообщениями. `help` показывает список.

## Настройки

Хранятся в `SharedPreferences` (`wmotiondetector.preference`):

| Ключ | Смысл | По умолчанию |
|---|---|---|
| `IS_ACTIVE` | детекция включена | `false` |
| `DELTA` | порог срабатывания (из 1600 ячеек) | `8` |
| `FRAME_INTERVAL` | интервал опроса кадров, мс | `400` |
| `SAVE_PHOTO` | не используется: кадры в галерею не пишутся | — |
| `MIN_SAVE_INTERVAL_SEC` | минимальный интервал между фото, с | `30` |
| `CAMERA_IDX` / `CAMERA_SIZE_IDX` / `CAMERA_ANGLE_IDX` | камера, размер, поворот | `0` |

Глобальные (`preference.main`): `AUTO_START`, `LOG_LEVEL`.

## Файлы на устройстве

- Фото: публичный альбом `Pictures/dozor` (API 29+ — через `MediaStore`, без
  разрешений на хранилище; API 26–28 — прямой записью в `/sdcard/Pictures/dozor/`).
- Логи: приватный каталог приложения `.../dozor/logs/` —
  `d2s.log.txt` (logback, ротация 3 МБ × 9), `motion.log` (события и heartbeat,
  ротация при 512 КБ в `motion.log.1`), `startup.txt` (маркер запуска).

## Структура репозитория

| Путь | Содержимое |
|---|---|
| `app/` | сервис, экраны, автозапуск, `ModuleManager` |
| `common/` | `FileStructure` (пути), настройки, интерфейсы модулей |
| `framework/` | фасад логирования (`ILogger` + logback) |
| `wmotiondetector/` | камера, алгоритм `MD`, сохранение фото, экран настроек |
| `PLAN.md` | план рекомендуемых исправлений с приоритетами |

## Состояние

Версия 0.1.2 (`versionCode 41`), название — Такирус (Takirus), `minSdk 26`, `targetSdk 34`, AGP 8.1.4, Gradle 8.4.
Известные проблемы и очередь работ — в [PLAN.md](PLAN.md). Тесты пока покрывают только
алгоритм детекции (`wmotiondetector/src/test`).

## Поддерживаемые платформы

- Минимальная версия Android: **8.0 (API 26)** — это `minSdk 26` в `app/build.gradle`.
- Архитектуры: **arm64-v8a** и **armeabi-v7a**. Нативные библиотеки TDLib лежат в
  `libtd/src/main/libs/<abi>/libtdjni.so` и в git не попадают.
- Сборка натива: `tools\build-tdlib.ps1 -Abi armeabi-v7a` или `-Abi arm64-v8a`.
  Скрипт распаковывает OpenSSL из `android_openssl.zip`, конфигурирует CMake с NDK 27,
  собирает `tdjni` и кладёт ужатую `.so` в модуль.
- Фото по движению уходят только в Telegram и удаляются после отправки; в галерею
  приложение не пишет.