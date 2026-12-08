---
name: nastolki-cloud-live-check
description: "Live end-to-end check of the «Настолки» cloud (nastolki-6kv.pages.dev /api/*) with a throwaway probe-… profile: test sync between two clients, then delete the probe rows from accounts, sessions, profile_games, members and libraries. Use after deploying server changes or sync changes, or when verifying the PWA and Android app see the same games."
---

# Живая проверка облака

## Шаги
1. Проверять на настоящем `https://nastolki-6kv.pages.dev/api/...`. Если из песочницы домен закрыт — через
   браузер/устройство владельца или эмулятор.
2. Завести пробный профиль с логином `probe-<что-то>`.
3. Сценарий: создать игру на клиенте A → появилась на B → поправить на B → дошло до A → удалить → удаление дошло.
   Для нативного: A = APK, B = PWA.
4. **Убрать за собой** строки пробы из `accounts`, `sessions`, `profile_games`, `members` и созданные пробой `libraries`.
5. **Данные настоящих пользователей не трогать.** Любое удаление/перезапись коллекций — только с согласия владельца.
