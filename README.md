# Веббраузер з інспектором

Настільний веббраузер на Java і Swing з рушієм Chromium через JCEF. Браузер відкриває сторінки HTTP і HTTPS. У вкладці **HTML** можна переглядати дерево документа й вибирати елементи безпосередньо на сторінці. Вкладка **Ресурси** показує адреси й HTTP-статуси запитів, вміст CSS та JavaScript і попередній перегляд зображень. Результати перевірки можна зберігати в PostgreSQL.

## Запуск на macOS

Для запуску на Mac з Apple Silicon встановіть JDK 25. Під час першого запуску Gradle завантажить залежності, а JCEF — нативні файли Chromium. Для цього потрібен інтернет.

```bash
git clone https://github.com/skelbigo/web-browser.git
cd web-browser
JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./gradlew run
```

У вікні браузера введіть адресу й натисніть **Відкрити** або Enter. Для збереження результатів перевірок окремо [запустіть PostgreSQL](#збереження-перевірок-у-postgresql).

## Демонстраційний сайт

Відкрийте другий термінал і виконайте команду в корені проєкту.

```bash
"$(/usr/libexec/java_home -v 25)/bin/java" scripts/DemoSite.java
```

Залиште сервер запущеним і введіть у веббраузері `http://127.0.0.1:8765/`. Розгорніть дерево на вкладці **HTML** або скористайтеся кнопкою **Вибрати елемент**. На вкладці **Ресурси** виберіть `style.css`, `app.js` чи `example.png` для попереднього перегляду.

| Шлях | Сценарій |
| --- | --- |
| `/` | Сторінка з HTML, CSS, JavaScript і зображенням |
| `/redirect` | Перенаправлення HTTP 302 на головну сторінку |
| `/missing` | Відповідь HTTP 404 |
| `/status/502` | Відповідь HTTP 502 |
| `/status/503` | Відповідь HTTP 503 |
| `/slow` | Відповідь із затримкою для перевірки адресного рядка під час завантаження |

## Збереження перевірок у PostgreSQL

1. Запустіть Docker Desktop. У корені проєкту створіть файл пароля, якщо його ще немає.

   ```bash
   mkdir -p data
   if [ ! -e data/postgresql.password ]; then
     (umask 077; set -C; openssl rand -hex 24 > data/postgresql.password)
   fi
   ```

   Якщо PostgreSQL уже ініціалізовано, використовуйте файл пароля з першого запуску.

2. Запустіть контейнер і перевірте його стан.

   ```bash
   docker compose up -d --wait
   docker compose ps
   ```

3. Відкрийте або оновіть сторінку в браузері. На вкладці **Ресурси** натисніть **Зберегти перевірку**. Після збереження застосунок покаже номер запису.

[Схема бази даних](src/main/resources/inspection-schema.sql) створюється під час першої ініціалізації PostgreSQL. Адреса сторінки й час збереження містяться в таблиці `public.inspection_sessions`. Пов’язані запити зберігаються в `public.resource_requests` і посилаються на перевірку через `inspection_id`.

### Перегляд даних в IntelliJ IDEA

У панелі **Database** виберіть **New → Data Source → PostgreSQL**. Укажіть параметри й натисніть **Test Connection**. Після підключення відкрийте таблиці схеми `public`. [Інструкція JetBrains](https://www.jetbrains.com/help/idea/postgresql.html)

| Поле | Значення |
| --- | --- |
| Host | `127.0.0.1` |
| Port | `55432` |
| Database | `browser_inspections` |
| User | `browser_inspector` |
| Password | Вміст файла `data/postgresql.password` |

## Тести й стиль коду

Запускайте перевірки з кореня проєкту у звичайному графічному сеансі macOS. Команда запускає тести та Checkstyle.

```bash
JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./gradlew check
```

Щоб також запустити інтеграційні тести PostgreSQL і перевірити 100% покриття рядків та гілок, спочатку запустіть базу даних і виконайте таку команду.

```bash
BROWSER_TEST_POSTGRES=1 JAVA_HOME="$(/usr/libexec/java_home -v 25)" \
  ./gradlew check jacocoTestCoverageVerification
```

Звіти доступні в `build/reports/tests/test/`, `build/reports/checkstyle/` та `build/reports/jacoco/test/html/`. Покриття JaCoCo охоплює код браузера й `DemoSite`.

## Структура проєкту

- [Пакет `ui`](src/main/java/ua/kpi/comsys/browser/ui) — головне вікно й навігація.
- [Пакет `engine`](src/main/java/ua/kpi/comsys/browser/engine) — сеанс Chromium і виклики DevTools.
- [Пакет `inspector`](src/main/java/ua/kpi/comsys/browser/inspector) — дерево HTML, мережеві події й попередній перегляд ресурсів.
- [Пакет `storage`](src/main/java/ua/kpi/comsys/browser/storage) — збереження результатів перевірок у PostgreSQL.
- [`DemoSite.java`](scripts/DemoSite.java) — локальний демонстраційний сервер.
