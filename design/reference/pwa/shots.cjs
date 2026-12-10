const { chromium } = require('playwright');
const OUT = process.argv[2], W = +process.argv[3], H = +process.argv[4];
const titles = ['Агрикола','Азул','Бэнг!','Билет на поезд','Брюгге','Взрывные котята','Гномы-вредители','Диксит','Доминион','Дженга','Имаджинариум','Каркассон','Кодовые имена','Колонизаторы','Крылья','Манчкин','Мафия','Немезида','Пандемия','Покорение Марса','Рыцарь-маг','Свинтус','Сквозь века','Соображарий','Спящие королевы','Тайный Санта','Труд','Уно','Фиеста мёртвых','Цитадели','Шакал','Эволюция','Элизиум','Activity','Alias','Brass','Cascadia','Everdell','Gloomhaven','Root','Splendor','Terraforming Mars','Wingspan'];
const cats = [['стратегия'],['семейная'],['вечеринка'],['кооператив'],['карточная'],['стратегия','экономика']];
(async () => {
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: W, height: H }, deviceScaleFactor: 2, isMobile: true, hasTouch: true, serviceWorkers: 'block' });
  const p = await ctx.newPage();
  await p.goto('http://localhost:4173/'); await p.waitForTimeout(2500);
  await p.screenshot({ path: `${OUT}/00-пустые-полки.png` });
  await p.evaluate(async ({ titles, cats }) => {
    const db = await new Promise((r, j) => { const q = indexedDB.open('nastolki'); q.onsuccess = () => r(q.result); q.onerror = j; });
    const libs = await new Promise((r) => { const t = db.transaction('libraries').objectStore('libraries').getAll(); t.onsuccess = () => r(t.result); });
    const lib = libs.find((l) => !l.code);
    const tx = db.transaction('games', 'readwrite'); const st = tx.objectStore('games'); const now = Date.now();
    titles.forEach((title, i) => st.put({ id: 'ref-' + i, libraryId: lib.id, title, minPlayers: 2 + (i % 3), maxPlayers: 4 + (i % 4), minMinutes: 20 + (i % 5) * 15, maxMinutes: 45 + (i % 5) * 20, minAge: 8 + (i % 3) * 2, complexity: 1 + (i % 5) * 0.8, categories: cats[i % cats.length], played: i % 3 === 0 ? true : undefined, note: i % 4 === 0 ? 'Хорошо идёт вчетвером. Правила объяснять 10 минут.' : undefined, barcodes: [], source: 'manual', createdAt: now, updatedAt: now }));
    await new Promise((r) => (tx.oncomplete = r));
  }, { titles, cats });
  await p.reload(); await p.waitForTimeout(2500);
  const shot = async (n) => { await p.waitForTimeout(900); await p.screenshot({ path: `${OUT}/${n}.png` }); };
  const esc = async () => { await p.click('#ftray-veil', { position: { x: 20, y: 20 } }).catch(()=>{}); await p.waitForTimeout(600); };
  await shot('01-главный-экран');
  await p.click('#find'); await p.keyboard.type('ка'); await shot('02-поиск');
  await p.click('#search .x'); await p.waitForTimeout(500);
  const f = await p.$$('#filters .f, .f'); if (f[0]) { await f[0].click(); await shot('03-фильтр-поднос-игроки'); await esc(); }
  const f2 = await p.$$('.f'); if (f2[4]) { await f2[4].click(); await shot('04-фильтр-поднос-категории'); await esc(); }
  await p.reload(); await p.waitForTimeout(2000);
  await p.click('#win .box >> nth=3'); await p.waitForTimeout(800);
  await p.waitForTimeout(800); await shot('05-игра-на-столе');
  const back = p.locator('text=На полку'); if (await back.count()) { await back.first().click(); await p.waitForTimeout(900); }
  await p.click('#bar .rb >> nth=0'); await shot('06-картотека'); await p.reload(); await p.waitForTimeout(2000);
  await p.click('#bar .rb >> nth=1'); await shot('07-добавить-выбор');
  const ch = p.locator('.choice'); console.log('choices', await ch.allInnerTexts());
  await ch.first().click(); await shot('08-импорт-через-ИИ');
  await p.reload(); await p.waitForTimeout(2000);
  await p.click('#bar .rb >> nth=1'); await p.waitForTimeout(600);
  await p.locator('.choice', { hasText: 'ручную' }).first().click(); await shot('08b-форма-игры');
  await p.reload(); await p.waitForTimeout(2000);
  await p.click('#bar .rb >> nth=2'); await shot('09-профиль'); await p.reload(); await p.waitForTimeout(2000);
  await p.click('#plaque'); await shot('10-выбор-полок'); await p.reload(); await p.waitForTimeout(2000);
  await p.click('#casedge'); await p.waitForTimeout(1200); await shot('11-инструментарий');
  await b.close();
})().catch((e) => { console.error(e); process.exit(1); });
