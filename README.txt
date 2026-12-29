Модули YouBlock
test
app/     MainActivity, главное меню, меню проектов, новый проект, тема, манифест, ru.txt
common/  ProjectData, SceneData, ProjectManager (проекты + сцены на уровне файлов),
         LanguageManager, ItemMenu, ItemOptions, шрифты и общие картинки
scene/   SceneMenu, NewScene, SceneEditor, SceneAssetManager

Зависимости: app -> common, scene;  scene -> common.

Пакеты не менялись (com.most.youblock), поэтому импорты между модулями
не нужны. Общий R (шрифты и картинки) импортируется явно: import com.most.youblock.common.R

Перед сборкой: открыть проект в AndroidIDE и выполнить Sync / перезагрузить Gradle.

libGDX
- core/      ядро игры на чистом Kotlin/JVM (YouBlockGame). Подключается и Android, и ПК.
- desktop/   запуск на ПК через LWJGL3 (DesktopLauncher).
- app/       GameActivity запускает core на Android через AndroidApplication.

Сборка Android:  ./gradlew :app:assembleDebug   (settings.gradle.kts)
Сборка ПК:       ./gradlew -p desktop-build :desktop:run
Готовый jar ПК:  ./gradlew -p desktop-build :desktop:jar

Сборка YouBlock.exe (Windows)
- Нужен полный JDK 17 (Temurin или Oracle) с утилитой jpackage. Проверка: jpackage --version
- Запустить package-windows.bat (или: gradlew.bat -p desktop-build :desktop:packageWindows)
- Результат: desktop\build\jpackage\output\YouBlock\YouBlock.exe
  Папка YouBlock содержит встроенную Java, её можно копировать на другой ПК целиком.
- jpackage работает только на той ОС, где запущен, поэтому exe собирается только на Windows.
