# TestRunner

Изолированный раннер для отладки собственных APK-сборок на Android 14 (API 34), minSdk 29.
Проект написан на Kotlin и C++; root, модификация системного раздела и обход SELinux не используются.

## Сборка

Требуются JDK 17, Android SDK 34, NDK 26.1 и CMake 3.22.1.

```bash
./gradlew assembleDebug
```

APK появится в `app/build/outputs/apk/debug/app-debug.apk`.
GitHub Actions выполняет ту же сборку на push и pull request и прикладывает APK к успешному запуску.
Номера успешных runs для этапов записаны в `PROGRESS.md`.

Приложение имеет launcher icon и `MAIN/LAUNCHER` activity, поэтому появляется в общем списке приложений.
После успешного SAF install выбранный guest запускается автоматически; кнопку запуска можно использовать повторно,
в том числе после пересоздания HostActivity.

## Архитектура

- `HostActivity` и `Installer`: SAF `ACTION_OPEN_DOCUMENT`, копирование APK и метаданные в Virtual Space.
- `VirtualContext`: изолированные files, cache, databases, shared preferences и external paths.
- `GuestLauncher` и `ClientProcessEntry`: `DexClassLoader`, пул процессов `:p0`–`:p3`.
- `VActivityManager` и `VPackageManager`: динамические proxy для hidden AMS/PMS interface без compile-time hidden API.
- `DaemonService`: foreground service с `specialUse` и permission `FOREGROUND_SERVICE_SPECIAL_USE`.
- `DiagnosticMemory`: UID-проверка через `Binder`, `process_vm_readv`, fallback на `/proc/<pid>/mem`, read/write/scan.

Все client-компоненты принадлежат одному `applicationId` и не используют `sharedUserId`, поэтому их UID совпадает
с UID runner. Это структурное свойство манифеста; совпадение UID на device ещё нужно проверить.

## Матрица тестов E1–E6

| Этап | Сценарий | Ожидаемый результат | Статус |
| --- | --- | --- | --- |
| E1 | `./gradlew assembleDebug` | Debug APK и native library собираются | CI зелёный |
| E1 | SAF-выбор собственного APK на Android 14 | APK и метаданные попадают в `files/virtual` | Device-тест required |
| E1 | Запуск guest Activity class через stub | Класс загружается через `DexClassLoader` | Device-тест required |
| E2 | Создание AMS/PMS proxy | Proxy создаются без compile-time hidden API | Сборка зелёная; runtime device-тест required |
| E3 | Две собственные сборки одновременно | Две разные записи `:pN`, один UID runner | Device-тест required |
| E4 | Чтение, запись и scan памяти собственного child process | Данные возвращаются; чужой UID получает `SecurityException` | Device-тест required |
| E5 | Foreground service `specialUse` на API 34 | Service запускается без root | Device-тест required |
| E5 | Hidden API reflection и scoped paths на API 34 | Ошибки логируются; virtual paths остаются изолированными | Device-тест required |
| E5 | Enforcing SELinux | Только штатные `process_vm_readv` и `/proc/<pid>/mem` | Не проверено на device |
| E6 | Static provenance scan | Нет кода/бинарников запрещённых контейнеров | Пройден |

Для device-проверки используйте только собственный debug APK и собственные test-сборки:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.testrunner/.HostActivity
adb shell ps -A -o PID,UID,NAME | grep com.example.testrunner
```

Чтение памяти проверяется для PID собственного `:pN`-процесса с известным адресом из отладочной сборки.
Не выполняйте memory API против чужих процессов; native layer дополнительно проверяет UID.

## Ограничения MVP

- Полная подмена текущего stub Activity через перехват `EXECUTE_TRANSACTION` не реализована.
  Реализована загрузка guest class и базовая reflection-обёртка `Instrumentation`.
- GOT/PLT hooks для `open/openat/fopen/stat/access` не подключены. `VirtualContext.redirectPath`
  предоставляет path-level redirection с проверкой canonical root; это не эквивалент syscall hook.
- `hidden API bypass library` и другие hook-библиотеки не подключены. Reflection может быть ограничен политикой API 34.
- Ptrace-инъекция диагностической библиотеки намеренно не реализована. Используются только
  `process_vm_readv` и `/proc/<pid>/mem`; enforcing SELinux требует device-проверки.
- Цели по скорости запуска, idle memory и latency memory read не измерялись на device.

## Provenance (E6)

- Все Kotlin-, C++, XML-, Gradle- и workflow-файлы проекта созданы с нуля для этого репозитория.
- `gradle/wrapper/gradle-wrapper.jar` — официальный Gradle wrapper v8.9.0 как build tool;
  бинарников сторонних контейнеров в проекте нет.
- Внешние зависимости: `androidx.core`, `androidx.appcompat`, `com.google.android.material` и их стандартные
  transitive dependencies. Исходный код контейнеров не копировался.
- Static scan по характерным именам запрещённых контейнеров не дал совпадений.
  Hook-библиотеки не подключены; `hidden API bypass library` упоминается только в комментариях о полной версии.
