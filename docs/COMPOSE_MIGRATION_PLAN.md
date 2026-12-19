# План перехода «Молнии» на Jetpack Compose

Дата фиксации: 2026-12-19  
Исходная ветка: `main`  
Исходный commit: `0622aca570cc8553d8a7bd355179f76a46ec0c28`  
Резервная ветка: `backup/pre-compose-migration-2026-12-19`  
Рабочая ветка миграции: `feature/compose-migration`

## Принципы

- Не заменять приложение целиком одним релизом.
- Сохранять `applicationId=ru.molniya.app`, подпись релизного APK и совместимость обновления, насколько позволяет исходный ключ подписи.
- Не удалять старые HTML/JS-экраны, пока Compose-аналоги не реализованы и не проверены.
- Перед отключением WebView экспортировать и проверить восстановление всех пользовательских данных и медиа.
- Каждая стадия должна собираться и проходить ручную проверку на устройстве.

## Что обнаружено в текущем проекте

- Android-оболочка на Kotlin с единственным экраном `MainActivity`, который показывает локальный `WebView`.
- Основной интерфейс находится в `app/src/main/assets/index.html` (около 186 КБ в текущем ответе API); в файле объединены разметка, стили и JavaScript.
- Включены JavaScript, DOM Storage, file access и геолокация WebView.
- JavaScript использует `localStorage` для темы, настроек Гоши и настроек RF; основные массивы данных инициализируются отдельно.
- Фото/медиа сохраняются в IndexedDB: база `molniya-media`, store `files`; ссылки на файлы имеют вид `idb:...`.
- Нативный Kotlin-код отвечает за TTS, SpeechRecognizer, разрешения, геолокацию, выбор файлов и переход в AlpineQuest.
- Есть тяжёлые UI-разделы: задачи, вылеты/статистика, погода, карта, оборудование, журнал, RF LAB; присутствуют графики и Leaflet-карта.

## Анализ доступных сведений о сбоях

- Последний CI workflow на исходном commit завершился успешно: run `50473792559`, задача `build`, шаг `Build debug APK` успешен.
- Среди последних 97 доступных workflow runs найдены ошибки CI. Например, run `50466582999` завершился ошибкой компиляции Kotlin: `Unresolved reference 'geolocationEnabled'`. Это ошибка сборки старого коммита, а не свидетельство runtime-вылета приложения; в актуальной версии сборка проходит.
- GitHub Actions не содержит logcat с пользовательского Android-устройства. По имеющимся данным установить точную причину вылетов нельзя.
- В коде есть несколько зон, которые нужно проверить инструментально: жизненный цикл WebView и его renderer process, повторные старты SpeechRecognizer, асинхронная загрузка IndexedDB-медиа, карта/графики и объём DOM/анимаций. Это гипотезы для проверки, не установленные причины.

## Предлагаемая архитектура Compose

- **UI:** Jetpack Compose + Material 3, Navigation Compose, единая тема «Молнии», адаптивные карточки/сетки и контролируемые анимации.
- **Состояние:** ViewModel + StateFlow; UI не хранит бизнес-логику и не обращается к хранилищам напрямую.
- **Локальные данные:** Room для задач, вылетов, напоминаний, журнала, оборудования и статистики; DataStore для простых настроек и предпочтений Гоши.
- **Файлы и фото:** app-private files с метаданными в Room; импорт старых бинарных объектов из IndexedDB с проверкой количества, размера и контрольных сумм.
- **Фоновые задачи:** WorkManager для надёжных напоминаний/периодических обновлений там, где это уместно.
- **Гоша:** отдельные Android-сервисы/обёртки для TextToSpeech и SpeechRecognizer с явным управлением состояниями, разрешениями и жизненным циклом.
- **Системные возможности:** Activity Result API для выбора файлов и разрешений; location через Android location API; карты и графики — отдельные Compose-компоненты/библиотеки после выбора требований.
- **Переходный период:** WebView остаётся доступным как Legacy screen. Нативные экраны Compose добавляются постепенно; обмен данными выполняется через единый слой Repository, а не через прямые вызовы UI.

## Этапы

1. **Зафиксировать резервную копию и диагностировать вылеты.** Сохранить исходный commit; получить logcat/bug report с устройства, Android version, модель устройства и шаги воспроизведения. Добавить обработку WebView renderer death и диагностические метки после получения логов.
2. **Подготовить Compose foundation.** Включить Compose плагины и зависимости, создать Compose Activity/навигационный каркас на отдельной ветке. Пока оставить Legacy WebView как экран.
3. **Слой хранения и миграция.** Описать все ключи localStorage и структуру основного JSON; реализовать экспорт/импорт IndexedDB; проверить round-trip миграцию на копии данных.
4. **Перенос экранов по одному.** Начать с простого раздела (например, настройки/профиль), затем задачи и напоминания, журнал/оборудование, вылеты/статистика, погода/карта и RF LAB.
5. **Перенос Гоши.** Сохранить выбор TTS-движка, голоса, стиль, темп, высоту, громкость и режим пробуждения; добавить тесты жизненного цикла.
6. **Стабилизация и удаление WebView только после проверки.** Проверить восстановление данных, поведение после обновления APK, работу в фоне/после поворота/при нехватке памяти и отсутствие регрессий.

## Что требуется для достоверного анализа вылетов

Нужен Android crash log именно с устройства. Предпочтительно подключить телефон к компьютеру и выполнить:

```bash
adb logcat -c
# воспроизвести вылет
adb logcat -d -v threadtime > molniya-crash-log.txt
```

Если есть Android Studio: открыть Logcat, выбрать процесс `ru.molniya.app`, воспроизвести вылет и сохранить блок от `FATAL EXCEPTION` / `Process: ru.molniya.app` до конца stack trace. Перед отправкой можно удалить личные данные из лога. Также полезны модель телефона, версия Android и точные действия перед вылетом.

## Критерии готовности миграции

- Все разделы и основные сценарии доступны.
- Количество записей до/после миграции совпадает; все фото и вложения открываются.
- Экспорт и восстановление пользовательских данных работают.
- Гоша сохраняет выбранные настройки и корректно переживает сворачивание/возврат в приложение.
- Нет необработанных crash/ANR в тестовых сценариях; сборка CI успешна.

## Инвентарь полного переноса (по исходному интерфейсу)

Ниже — обязательный объём переноса. Это не список уже перенесённых экранов, а контрольный перечень для проверки паритета.

- Главная панель: шапка, часы/дата, навигация, визуальная тема и звуковые эффекты.
- Гоша: плавающая кнопка, диалог/чат, микрофон, распознавание команд, режим ожидания имени, TTS-движок, голос, манера речи, скорость, высота, громкость и тест голоса.
- Настройки: тема, звуки, разрешения, сведения о версии и экспорт/импорт.
- Задачи: области задач, создание, заметки, приоритет, срок, списки, карточка/детали и фотографии.
- Полёты и статистика: журнал полётов, длительность, дистанция, сортировка, вкладки статистики и таймер.
- Погода: текущие условия, ветер/порывы/направление, влажность, давление, видимость, осадки, УФ, прогноз по высотам, почасовой прогноз и прогноз на 7 дней.
- Карта и геопозиция: координаты, точка погоды, открытие внешней карты.
- Оборудование и журнал.
- RF LAB: координаты точек A/B, видеолиния и линия управления, модели TX/RX, частоты, мощности, усиления, чувствительность, высота и наземные параметры.
- Медиа: импорт и просмотр фотографий/файлов, перенос всех записей IndexedDB и восстановление ссылок на вложения.
- 3D-ресурсы и графические элементы, включая существующую модель спиральной антенны.

## Реализация на ветке Compose

- Исходный MainActivity.kt сохранён как LegacyActivity.kt без удаления старой WebView-реализации.
- Новый MainActivity.kt стал нативной точкой входа Jetpack Compose.
- Добавлены Compose compiler plugin, Compose BOM, Activity Compose и Material 3.
- На стартовом экране есть безопасный переход к полной старой версии, чтобы функции оставались доступны в период миграции.
- CI workflow настроен на push в feature/compose-migration; результат сборки этой ветки ещё не получен, поэтому текущий каркас нельзя считать проверенным APK.
- Реальная миграция экранов и пользовательской базы ещё впереди. Ни одна старая запись или IndexedDB-фотография не должна удаляться до успешного round-trip теста экспорта/импорта.

## Следующая техническая очередь

1. Получить успешную сборку Compose-ветки и устранить ошибки компиляции.
2. Добавить тестируемый экспорт старых данных из WebView (localStorage + IndexedDB) в единый архив с manifest и SHA-256 для каждого медиафайла.
3. Реализовать импорт архива в Room/DataStore + файловое хранилище и сверку количества записей/контрольных сумм.
4. Переносить каждый экран из инвентаря в Compose, сверяя сценарии с LegacyActivity.
5. Перевести точку входа на полностью нативный экран только после покрытия функций и проверки данных.
## Текущий статус работ (обновлено 2026-12-19)

- Compose entry screen and Gradle Compose setup are present on feature/compose-migration.
- The original WebView activity is preserved as LegacyActivity; its old MainActivity references were renamed to LegacyActivity so the classes can coexist.
- The Compose home screen opens the complete legacy app and has a dedicated full-backup action.
- Full-backup export is implemented in LegacyActivity: localStorage values and every IndexedDB database/object store are serialized; object-store primary keys are preserved; Blob/File values are converted to base64 with MIME/name metadata. The user chooses the destination through Android's document picker.
- Backup import, restore verification and checksums are not implemented yet. Do not uninstall/clear app data or treat the export as a verified migration until import and round-trip tests exist.
- The CI workflow file includes feature/compose-migration, but no workflow run result was available from the GitHub connection at this checkpoint. The branch must still pass an actual Gradle assembleDebug before distributing an APK.

### Backup format

The export is JSON with format `molniya-backup`, version `1`, creation timestamp, a `localStorage` object, and an `indexedDB` array. Each database entry carries its name/version and stores; each store carries entries as `{key, value}` pairs. Blob values use a tagged object containing MIME type, optional filename and base64 data. This format is designed to preserve out-of-line IndexedDB keys as well as media bytes.

### Immediate next engineering tasks

1. Add automated schema/size checks and a restore importer that recreates IndexedDB databases, stores, keys and Blob values without overwriting existing data by default.
2. Verify export/import round-trip on a test profile and compare record counts, key sets and media SHA-256 checksums.
3. Implement native Room/DataStore repositories only after the JSON backup can be restored reliably; keep the backup archive as rollback source.
4. Port the dashboard and one feature screen at a time into Compose, retaining LegacyActivity until feature parity is demonstrated.
5. Capture real device crash logs before asserting the original crash cause is fixed.

### Экспорт больших резервных копий

Экспорт из WebView передаёт JSON в нативный мост порциями по 48 KiB, а не одним вызовом JavaScript-интерфейса. Нативная сторона проверяет последовательность и число частей, собирает JSON и только после полного получения открывает системный выбор места сохранения. Ошибка/пропуск части прерывает экспорт; файл не объявляется сохранённым до успешной записи через ContentResolver. Это уменьшает риск превышения лимита Binder на один вызов, но пока не является потоковой записью на диск: очень большие архивы всё ещё требуют памяти для собранного JSON. Перед переносом хранилища нужны реальные тесты на устройстве с крупной медиатекой.


### Compose preview dashboard

Добавлена новая стартовая панель на Jetpack Compose в тёмной технологичной теме: обзорные карточки, демонстрационный график активности, навигация и плитки всех прежних направлений — задачи, вылеты, погода, карта, статистика, напоминания, оборудование, журнал, RF LAB, медиа, 3D-студия и Гоша. На каждой странице явно оставлена кнопка перехода к прежней реализации. Числа и график в новой панели помечены как демонстрационные: реальные пользовательские данные ещё не подключены к Compose-экрану.

Для тестирования нужен debug APK. На момент этой записи GitHub Actions run для коммита панели не обнаружен; установка и runtime-проверка на устройстве ещё не выполнены. Не считать preview заменой старой версии.


### Реализация проверки архива в Compose (2026-12-19)

- Добавлен `BackupArchiveValidator`: ограничение размера входного файла 256 MiB, проверка формата/версии, структуры localStorage и IndexedDB, уникальности имён баз и stores, наличия key/value у записей, корректности Base64 для Blob и суммарного объёма медиа.
- На Compose-панели добавлен выбор JSON-архива через системный документ-пикер и read-only отчёт: число localStorage-ключей, баз, хранилищ, записей и медиафайлов.
- Проверка не восстанавливает и не перезаписывает данные. Это намеренно безопасный промежуточный этап: импорт/rollback и сверка SHA-256 ещё не реализованы.
- Архив читается ограниченным потоком с лимитом 256 MiB до разбора JSON; декодирование Base64 выполняется при структурной проверке.
- CI для этой серии изменений должен подтвердить компиляцию. До успешного workflow run и проверки на устройстве этот этап не считается протестированным.


### Полный инвентарь старого приложения для переноса

Инвентарь сверяется с фактической реализацией `app/src/main/assets/index.html`, а не только с названиями плиток Compose.

- **Основной интерфейс и настройки:** тема, настройки приложения, звук, версия, навигация.
- **Гоша:** движок и голос, выбор голоса, скорость/высота/громкость, тест речи, микрофон, режим пробуждения, диалог, голосовые команды, создание задач и запись голосовых событий.
- **Задачи:** области задач, создание/редактирование, приоритет, срок, заметки, фото, списки и карточка подробностей.
- **Вылеты:** создание и ведение полётов, дата, длительность, дистанция, заметки/параметры, сортировка и таймер.
- **Статистика:** вкладки статистики, агрегирование и графики.
- **Погода:** геолокация/точка прогноза, геокодирование, текущие условия, ветер и порывы, влажность, давление, видимость, облачность, осадки, UV, высоты и прогнозы по часам/дням, заметки пилота.
- **Карта:** координаты, открытие карты и статус точки.
- **RF LAB:** каталоги передатчиков/приёмников видео и управления, частоты, мощность, усиление, чувствительность, высота/рельеф, потери, запас линии, профиль трассы и карта.
- **Медиа:** сохранение/загрузка медиа, URL-объекты изображений и фотографии записей.
- **Напоминания, оборудование и журнал:** требуется отдельная сверка исходных обработчиков и моделей данных; названия разделов сами по себе не считаются реализованным переносом.
- **3D-студия:** требуется сверка исходной реализации модели и интерактивных действий до нативной замены.

Правило завершения переноса: каждый пункт должен иметь нативный экран, модель данных, сохранение/загрузку, основные действия и проверку; если исходный модуль зависит от внешнего сервиса или разрешения, нативная версия должна корректно обрабатывать отказ/отсутствие разрешения. До этого LegacyActivity остаётся доступной.


### Требование к финальной сборке: только нативное приложение

- Финальная APK не должна содержать LegacyActivity, WebView wrapper, HTML/JS интерфейс или переходы в старую версию.
- Все перечисленные пользовательские функции должны быть реализованы нативно на Kotlin/Jetpack Compose с сохранением/миграцией пользовательских данных.
- Старый исходный код может использоваться только как временный источник спецификации во время разработки; он не является частью конечного пользовательского приложения.
- Перед удалением LegacyActivity и HTML assets необходимо завершить функциональный перенос, миграцию данных и тесты. После этого удалить legacy-компоненты, разрешения/bridge, ненужные assets и обновить manifest.
- Финальный критерий приёмки: APK запускается в нативном Compose интерфейсе, все разделы работают без WebView и без вызова LegacyActivity; резервная копия/восстановление данных проверены.


### Native Compose implementation milestone (2026-12-19)

Implemented in the Compose branch (CI verification pending for the newest commits):

- Native task records with create/edit/delete, completion state, priority, due date, notes, and the six legacy task areas.
- Native flight log with create/edit/delete, date, duration, distance, board, pilot, location, status, and notes.
- Native local persistence for tasks, flights, reminders, equipment notes, and journal entries using app-private SharedPreferences JSON.
- Native reminders/equipment/journal CRUD and initial flight-derived statistics.
- Native JSON backup export and explicit-confirmation restore.
- Legacy archive restore maps zhuk tasks/flights, molniyaTaskAreas, reminders, equipment needs, and journal text into native records.
- Legacy media/IndexedDB blobs, task photos, video attachments, weather, map, RF LAB, 3D studio, and Gosha are not yet fully migrated. The restore flow explicitly reports that media and other sections are not imported.
- This is an incremental functional milestone, not full parity and not a release-ready APK. LegacyActivity/assets remain temporarily in the project as migration source and must be removed after the remaining native modules and data migration are implemented and tested.


### Legacy runtime removal (2026-12-19)

Per product direction, the old WebView application is no longer shipped or launchable from the native app:

- Removed the LegacyActivity manifest entry and source class.
- Removed app/src/main/assets/index.html, so the old HTML/JavaScript application is not packaged in the APK.
- The Compose MainActivity is the only launcher/runtime entry point.
- Backup JSON remains the migration interchange format. The old runtime is not retained as an in-app fallback.
- Remaining work is native parity: weather/map/RF LAB/Gosha/3D/media are in progress and still need validation; old IndexedDB media and all legacy records are not yet fully migrated. The APK must not be described as complete until these paths and restore safety are tested.
