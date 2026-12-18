# TestRunner

Изолированный раннер для отладки собственных APK-сборок на Android 14 (API 34), minSdk 29.
Проект написан с нуля на Kotlin и C++; сторонние контейнеры и их бинарные артефакты не используются.

## Сборка

Требуются JDK 17, Android SDK 34, NDK 26.1 и CMake 3.22.1.

```bash
./gradlew assembleDebug
```

APK появится в `app/build/outputs/apk/debug/app-debug.apk`.
GitHub Actions выполняет ту же сборку и прикладываетartifact к каждому успешному запуску.

## Текущий объем MVP (E1)

- SAF-установка APK в `files/virtual/apks` и создание изолированного каталога данных;
- `VirtualContext` с переопределением файловых, кешевых, database и shared-preferences путей;
- `DexClassLoader`, базовый `StubActivity0` и reflection-обёртка `Instrumentation`;
- foreground `DaemonService` с типом `specialUse`;
- native bridge с `process_vm_readv` и fallback на `/proc/<pid>/mem`.

Загрузка класса guest-Activity проверяется, но полная подмена текущего экземпляра Activity через
`EXECUTE_TRANSACTION` ещё не реализована. Это явное ограничение MVP; для полной версии потребуются
hidden API compatibility и нативный hook. Ptrace-инъекция и обход SELinux не используются.

Установка и запуск выполняются только для авторизованных собственных сборок. Native memory API
проверяет UID целевого процесса; root и модификация системного раздела не требуются.
