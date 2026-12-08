---
name: nastolki-session-start
description: "Start-of-session routine for the «Настолки» repo (board game library PWA, ArrakturIL/Game_library_APK). Use at the very beginning of any work session or when picking the next task: read docs/STATUS.md, recent commits, open PRs and DECISIONS before writing code. Начало работы, «продолжай», «что дальше»."
---

# Начало сессии

Цель: понять, где проект сейчас, и взять **одну** задачу.

## Шаги
1. Прочитать `docs/STATUS.md` целиком: «Сделано», «В работе», «Очередь», «Нужно от владельца», «Бэклог».
2. Посмотреть, что изменилось:
   ```bash
   git fetch origin && git log --oneline -15 origin/main
   ```
   и открытые PR (свои черновики могут ждать «да» владельца).
3. Пробежать последние записи `docs/DECISIONS.md`: что владелец решил или отменил.
4. Задача про облако — открыть `src/server/api.ts`, `src/data/sync.ts`, `migrations/`.
   Про нативное приложение — скилл `nastolki-native-android`.
5. Взять первую задачу из «В работе» (или то, что попросил владелец) и довести до конца.
   Не вести несколько задач параллельно.

## Выход
Одна выбранная задача и понимание текущего состояния. Владельцу ничего не писать, пока нет результата или вопроса.
