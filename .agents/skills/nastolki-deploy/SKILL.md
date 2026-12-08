---
name: nastolki-deploy
description: "How «Настолки» ships: merging to main runs .github/workflows/check.yml (npm run check, then wrangler pages deploy to nastolki-6kv.pages.dev); the repo uses SHA-256 object format so actions/checkout fails and every workflow must git clone manually; APK builds come from a GitHub Actions workflow. Use when deploying, writing or fixing a CI workflow, or releasing an APK."
---

# Выкладка

## PWA и сервер
Мерж в `main` → `.github/workflows/check.yml`: `npm ci` → `npm run check` →
`npx wrangler pages deploy dist --project-name nastolki` → https://nastolki-6kv.pages.dev.
Секрет репо `CLOUDFLARE_API_TOKEN` уже есть. Новые переменные/секреты Pages подхватываются **только новой выкладкой**.

## Репозиторий в формате SHA-256
`actions/checkout` **не работает**. В любом workflow (и Android тоже) клонировать так:
```yaml
- name: Checkout
  run: |
    git clone --no-checkout --depth=1 "https://github.com/${GITHUB_REPOSITORY}.git" .
    git fetch --depth=1 origin "${GITHUB_REF}"
    git checkout --detach FETCH_HEAD
```

## APK
Сборка, подпись и раздача — в скилле `nastolki-native-android` (references/SPEC.md, раздел 10).
Раздача APK семье (GitHub Release / файл на сайте / мессенджер) — **решает владелец**.

## После выкладки
Проверить живьём: открыть сайт / поставить APK, пройти главный сценарий.
