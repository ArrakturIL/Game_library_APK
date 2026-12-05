# Настолки

Библиотека настольных игр: каталог своей коллекции, поиск, фильтры и случайный выбор игры.
PWA: ставится на экран «Домой» на iPhone и Android. APK отложен.

Статус и планы: [docs/STATUS.md](docs/STATUS.md). Решения: [docs/DECISIONS.md](docs/DECISIONS.md). Дизайн: [docs/DESIGN.md](docs/DESIGN.md).

## Запуск

Нужен Node.js 22+.

```bash
npm install
npm run dev        # разработка: http://localhost:5173
npm run check      # lint + typecheck + тесты + сборка (то же, что в CI)
npm run build      # сборка PWA в dist/
npm run preview    # посмотреть собранную PWA
```

## Выкладка
Каждый пуш в `main` после проверок выкладывается на Cloudflare Pages (проект `nastolki`, отдельный аккаунт «Настолок»):
https://nastolki-6kv.pages.dev. Нужен секрет репозитория `CLOUDFLARE_API_TOKEN` (права: Cloudflare Pages — Edit).

## PWA на iPhone
Открыть https://nastolki-6kv.pages.dev в Safari → «Поделиться» → «На экран „Домой“».

## Android
Открыть https://nastolki-6kv.pages.dev в Chrome → меню → «Установить приложение».
