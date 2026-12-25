import panel from '../../assets/scene/panel.webp'
import folder from '../../assets/scene/folder_book.webp'
import folderPage from '../../assets/scene/folder_page.webp'
import ledger from '../../assets/scene/ledger_page.webp'
import ribbon from '../../assets/scene/ribbon.webp'
import card from '../../assets/scene/kc_card.webp'
import tab from '../../assets/scene/kc_tab.webp'
import drawerFront from '../../assets/scene/drawer_front.webp'
import plaque from '../../assets/scene/plaque.webp'
import nameplate from '../../assets/scene/nameplate.webp'
import medallion from '../../assets/scene/roundbtn.webp'
import medal from '../../assets/scene/medal.webp'
import lacquer from '../../assets/scene/redbtn.webp'
import scorepad from '../../assets/scene/scorepad.webp'
import note from '../../assets/scene/note.webp'
import panelMap from '../../assets/relief/panel.webp'
import folderMap from '../../assets/relief/folder.webp'
import folderPageMap from '../../assets/relief/folder_page.webp'
import ledgerMap from '../../assets/relief/ledger.webp'
import ribbonMap from '../../assets/relief/ribbon.webp'
import cardMap from '../../assets/relief/kc_card.webp'
import tabMap from '../../assets/relief/kc_tab.webp'
import drawerFrontMap from '../../assets/relief/drawer_front.webp'
import plaqueMap from '../../assets/relief/plaque.webp'
import nameplateMap from '../../assets/relief/nameplate.webp'
import medallionMap from '../../assets/relief/roundbtn.webp'
import medalMap from '../../assets/relief/medal.webp'
import lacquerMap from '../../assets/relief/redbtn.webp'
import scorepadMap from '../../assets/relief/scorepad.webp'
import noteMap from '../../assets/relief/note.webp'

/** many — таких на листе сотни: освещаем один раз, дальше всем ставим один и тот же готовый рисунок.
 * Рисунок с картой высот. Числа из Relief.kt: глубина в точках, на какой высоте лежат слова, насколько вещь приподнята и как темна её тень. */
export interface Art { art: string; map: string; depth: number; rest: number; lift: number; shadow: number; calm?: boolean; dye?: readonly [number, number, number]; many?: boolean; slice?: readonly [number, number, number, number] }
const art = (a: string, map: string, depth: number, rest: number, lift: number, shadow: number): Art => ({ art: a, map, depth, rest, lift, shadow })

export const PANEL = art(panel, panelMap, 12, 0, 0.5, 0.6)
export const FOLDER = art(folder, folderMap, 9, 0.05, 0.5, 0.6)
export const FOLDER_PAGE = art(folderPage, folderPageMap, 9, 0.05, 0.12, 0.5)
export const LEDGER = art(ledger, ledgerMap, 10, 0.12, 0.5, 0.6)
export const RIBBON = art(ribbon, ribbonMap, 3, 0.4, 0.8, 0.6)
export const CARD = art(card, cardMap, 5.5, 0.55, 0.5, 0.5)
export const TAB: Art = { ...art(tab, tabMap, 5, 0.55, 0.5, 0.55), many: true }
/** Карточки куплены в разные годы, оттенок выбирает dye() в cardDrawer.ts. Те же числа — в .kd0….kd4. */
const PAPERS = ([[-0.08, 0.03, 0], [-0.2, 0.06, 0.06], [0, -0.01, 0], [-0.12, 0.04, 0.04], [-0.25, 0.07, 0.08]] as const).map((dye): Art => ({ ...CARD, dye, many: true }))
export const DRAWER_FRONT = art(drawerFront, drawerFrontMap, 9, 0.25, 0.8, 0.8)
export const PLAQUE: Art = { ...art(plaque, plaqueMap, 5, 0.3, 0.5, 0.55), calm: true, slice: [120, 70, 30, 18] }
export const NAMEPLATE = art(nameplate, nameplateMap, 5, 0.3, 0.7, 0.6)
export const MEDALLION = art(medallion, medallionMap, 4.5, 0.28, 0.2, 0.55)
export const MEDAL = art(medal, medalMap, 5, 0.7, 0.4, 0.6)
export const LACQUER = art(lacquer, lacquerMap, 6, 0.7, 0.4, 0.55)
export const SCOREPAD = art(scorepad, scorepadMap, 14, 0.3, 0.4, 0.65)
export const NOTE = art(note, noteMap, 5, 0.5, 1.2, 0.5)

type Color = readonly [number, number, number, number]
/** Фишка без рисунка, из формулы (Token.kt): цвета лица сверху и снизу, латунный ободок; high < 0 — углубление. */
export interface Token { radius: number; high: number; rim: number; above: Color; below: Color; brass: Color; dark: number; metal: number; grain: number }
const c = (argb: number): Color => [((argb >>> 16) & 255) / 255, ((argb >>> 8) & 255) / 255, (argb & 255) / 255, (argb >>> 24) / 255]
const token = (radius: number, high: number, rim: number, above: number, below: number, brass: number, dark = 0.4, metal = 0, grain = 0): Token =>
  ({ radius, high, rim, above: c(above), below: c(below), brass: c(brass), dark, metal, grain })

export const TRAY = token(16, 9, 2, 0xff4a2512, 0xff2c150a, 0xffc99a45, 0.4, 0, 0.3)
export const CHOICE = token(22, 4, 1.4, 0xff38200f, 0xff24110a, 0xffd9ac58)
export const CHOSEN = token(22, 4, 1.4, 0xffe6c27a, 0xffc08f3a, 0xffd9ac58, 0.4, 1)
export const KEY = token(28, 5, 1.8, 0xff6a3a18, 0xff3a1c08, 0xffc9963f)
export const KEY_ON = token(28, 5, 1.8, 0xffe6c27a, 0xffc08f3a, 0xffc9963f, 0.4, 1)
export const BOARD = token(14, 6, 1.8, 0xff6e3f1c, 0xff3e1f0a, 0xffd9ac58, 0.4, 0, 0.3)
export const GROOVE = token(22, -3, 1, 0x8c140a04, 0xff140a04, 0x99d9a443, 0.6)
export const FIELD = token(8, -3, 1, 0xebfffaec, 0xfffffaec, 0x997a4a22, 0.42)

export type Kind = Art | Token
export const isArt = (k: Kind): k is Art => 'map' in k

/** Что из чего сделано: первое подошедшее правило. */
export const RULES: readonly (readonly [string, Kind])[] = [
  ['.sheet:not(.kt), .tsheet .paper:not(.pad .paper)', PANEL],
  ['.fbook', FOLDER], ['.fleaf', FOLDER_PAGE],
  ['.jbook .jlies, .jbook .jsheet', LEDGER], ['.jrib i', RIBBON],
  ['.kc .tab', TAB], ...PAPERS.map((p, i) => [`.kd${i}`, p] as const), ['.knote', CARD], ['.kfront', DRAWER_FRONT],
  ['.choice', PLAQUE], ['.choice .ci, .pclose, .tool .tbar .rb .i', MEDALLION],
  ['.tool .plate, #fp .plate', NAMEPLATE],
  ['.dsum, #fp .num', MEDAL],
  ['.save, .tool .red, #fp .again, #ftray .fbtns .fok', LACQUER],
  ['.pad', SCOREPAD],
  ['#ftray', TRAY], ['#ftray .opts button.on', CHOSEN], ['#ftray .opts button, #ftray .fbtns button', CHOICE],
  ['.presets button.on, .hgreset, .ftabs button[aria-pressed=true], #fp .modes button[aria-selected=true]', KEY_ON],
  ['.ftabs button', CHOICE], ['.presets button, .keys button', KEY],
  ['.quill', BOARD], ['#fp .modes', GROOVE],
  ['.sheet input:not([type=file]):not([type=checkbox]), .sheet textarea, .tsheet input, .tsheet textarea, .pf-in', FIELD],
]
