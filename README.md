# Настолки

Библиотека настольных игр: каталог своей коллекции, поиск, фильтры и случайный выбор игры.
Одна кодовая база: PWA для iPhone и APK для Android (Capacitor).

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

## PWA на iPhone
Открыть адрес приложения в Safari → «Поделиться» → «На экран „Домой“».

## APK для Android
Будет добавлено на этапе сборки APK (Capacitor).
