# Веббраузер з інспектором

Настільний застосунок на Java і Swing використовує Chromium через JCEF. Веббраузер відкриває сторінки HTTP і HTTPS, а вбудований інспектор показує дерево HTML, атрибути елементів і мережеві запити. У панелі «Ресурси» можна переглянути CSS, JavaScript і зображення, а також зберегти результати перевірки в PostgreSQL.

## Запуск

Для запуску на Mac з Apple Silicon потрібен JDK 25. Для збереження перевірок також потрібен Docker із Docker Compose. Для перегляду таблиць використовуйте панель **Database** в IntelliJ IDEA.

~~~bash
git clone https://github.com/skelbigo/web-browser.git
cd web-browser
JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./gradlew run
~~~

Під час першого запуску JCEF завантажить нативні файли Chromium. Коли відкриється вікно браузера, введіть адресу й натисніть «Відкрити» або Enter.

## Демонстраційний сайт

У другому вікні термінала, з кореня проєкту, запустіть локальний сервер.

~~~bash
"$(/usr/libexec/java_home -v 25)/bin/java" scripts/DemoSite.java
~~~

Відкрийте `http://127.0.0.1:8765/` у застосунку. На вкладці «HTML» можна переглянути дерево й вибрати елемент на сторінці. На вкладці «Ресурси» можна переглянути `style.css`, `app.js` і `example.png`.

| Шлях | Сценарій |
| --- | --- |
| `/` | Завантаження демонстраційної сторінки та її ресурсів |
| `/redirect` | Перенаправлення HTTP 302 на головну сторінку |
| `/missing` | Відповідь HTTP 404 |
| `/status/502` | Відповідь HTTP 502 |
| `/status/503` | Відповідь HTTP 503 |
| `/slow` | Відповідь із затримкою |

## Збереження перевірок у PostgreSQL

Запустіть Docker. Якщо файла `data/postgresql.password` ще немає, створіть його один раз у корені проєкту.

~~~bash
mkdir -p data
(umask 077; set -C; openssl rand -hex 24 > data/postgresql.password)
~~~

Запустіть PostgreSQL і дочекайтеся готовності сервера.

~~~bash
docker compose up -d --wait
~~~

Завантажте демонстраційну сторінку та натисніть **Ресурси → Зберегти перевірку**. Таблиця `public.inspection_sessions` містить адресу сторінки та час збереження. Таблиця `public.resource_requests` містить мережеві запити цієї перевірки. [SQL-схема](src/main/resources/inspection-schema.sql)

## Підключення PostgreSQL в IntelliJ IDEA

1. Відкрийте **View → Tool Windows → Database**.
2. Натисніть **+ → Data Source → PostgreSQL** та заповніть поля.

   | Поле | Значення |
   | --- | --- |
   | Host | `127.0.0.1` |
   | Port | `55432` |
   | Database | `browser_inspections` |
   | User | `browser_inspector` |
   | Password | Вміст файла `data/postgresql.password` |

   Щоб скопіювати пароль без переносу рядка, виконайте в терміналі цю команду та вставте пароль у поле **Password**.

   ~~~bash
   tr -d '\r\n' < data/postgresql.password | pbcopy
   ~~~

3. Завантажте JDBC-драйвер, якщо IntelliJ IDEA запропонує це. Натисніть **Test Connection**, а після успішної перевірки натисніть **OK**.
4. У панелі **Database** розгорніть **browser_inspections → public → tables**. Якщо `public` не відображається, виберіть цю схему на вкладці **Schemas** у властивостях підключення.

[Інструкція JetBrains з підключення PostgreSQL](https://www.jetbrains.com/help/idea/postgresql.html)

## Перевірка проєкту

~~~bash
JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./gradlew check
~~~

Щоб також запустити інтеграційний тест збереження і відкату транзакції, запустіть PostgreSQL та виконайте команду нижче.

~~~bash
BROWSER_TEST_POSTGRES=1 JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./gradlew check
~~~

## Діаграми

- [Архітектура браузера та інспектора](docs/diagrams/browser-and-inspector.png)
- [Попередній перегляд мережевих ресурсів](docs/diagrams/resource-preview-patterns.png)
- [Вихідний файл обох діаграм для diagrams.net](docs/diagrams/browser-architecture.drawio)
