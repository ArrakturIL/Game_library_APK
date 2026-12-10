---
name: nastolki-game-assets
description: "Painted art assets for «Настолки» (cabinet, table, brass plates, meeples, parchment): write image prompts for the owner in the exact required chat format, then process the PNG originals (trim, resize, WebP with alpha) into src/assets/scene or Android res/drawable-nodpi. Use when a new UI item, icon, button, panel or illustration is needed or the owner sends new pictures."
---

# Картинки и ассеты

Ассеты владелец рисует в ChatGPT. Оригиналы (PNG) — у него на компьютере:
`C:\Users\arrak\OneDrive\Desktop\Game_Library_APK\assets\`. Обработанные — в репо `src/assets/scene/*.webp`.

## 1. Промпты (формат строгий, владелец ругался за нарушения)
- **Прямо в чат, не файлом.**
- На каждый предмет: **жирная русская подпись** + **отдельный code-блок на английском**.
- **Первая строка всегда:** `Same painted style as the cabinet and the table.`
- **Один предмет на картинку.**
- В конце: `No text. Transparent background, PNG, square` (или `aspect 3:4` и т.п.).
- Вид: предметы — три четверти сверху; кнопки и таблички — строго анфас; центр пустой (надпись ставит код).

Пример:

**Латунная табличка для названия**
```
Same painted style as the cabinet and the table.
A wide engraved brass nameplate with four small screws, strictly front view, soft warm lamp light from above,
empty smooth center area for text. No text. Transparent background, PNG, aspect 4:1.
```

## 2. Обработка
1. Обрезать прозрачные поля (trim), выровнять по центру.
2. Размер: пиксели сцены × 3 (предмет 60 pt → 180 px).
3. **WebP с альфой**, качество 80–85. Цель — десятки КБ, не мегабайты.
4. Куда: PWA `src/assets/scene/<имя>.webp`; Android `app/src/main/res/drawable-nodpi/<имя>.webp`
   (латиница, нижний регистр, `_`).
5. Тянущиеся панели/рамки — проверить растяжение (Android: 9-patch или отрисовка частями).
6. Шрифты (OFL, Google Fonts): Kurale, PT Serif, Marck Script, Bad Script — встроены, не из сети.
7. **Для «живой комнаты» (ТЗ, раздел 7.0):** к слоям сцены агент сам генерирует normal/depth-карты скриптом
   (`tools/`, например Depth Anything V2 Small или эвристика по яркости) и кладёт рядом (`<имя>_n.webp`).
   Для живого света просить у владельца предметы **отдельными слоями** (коробка, крышка, ручка, тень — по отдельности).
   Blender и т.п. — только headless-скрипты агента; владелец 3D не моделирует.

## Стиль
Нынешний: комната вечером, орех, латунь, зелёное сукно, тёплый свет. Коробки на полках квадратные, с толщиной,
вертикально, одной высоты, ровно. На латуни — гравировка, на дереве и сукне — золото, на бумаге — чернила.
**Дизайн готовый:** в APK — те же файлы из `src/assets/scene/`, ничего не перерисовывать и не заменять
(`docs/gpt/4-ДИЗАЙН-ПЕРЕНОС.md`). Новый ассет — только когда владелец сказал «да» новому элементу. Свободные ресурсы
(для эффектов: шум, текстуры для теней и бликов): текстуры Poly Haven и ambientCG (CC0),
графику Kenney (CC0), шрифты Google Fonts (OFL), иконки Phosphor/Tabler (MIT).
