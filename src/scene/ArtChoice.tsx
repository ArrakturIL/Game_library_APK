/** Значки выбора — те же пути, что в APK (PlaqueChoice.kt). */
const ICONS = {
  import: 'M12 3l1.8 4.6L18.5 9l-4.7 1.6L12 15l-1.8-4.4L5.5 9l4.7-1.4z M18 15l.8 2 2 .8-2 .8-.8 2-.8-2-2-.8 2-.8z',
  collection: 'M4 6h16v13H4z M4 10h16 M9 6v13',
  file: 'M6 3h8l4 4v14H6z M14 3v4h4 M9 12h6 M9 16h6',
  scan: 'M4 7V4h3 M17 4h3v3 M20 17v3h-3 M7 20H4v-3 M8 8v8 M11 8v8 M13 8v8 M16 8v8',
  bgg: 'M16.5 10.5a6 6 0 1 1-12 0a6 6 0 1 1 12 0z M15 15l5 5',
  manual: 'M4 20l1-4L16 5l3 3L8 19z M14 7l3 3',
  library: 'M5 4h4v16H5z M10 4h4v16h-4z M15 5l3.6-.8 3 15.4-3.6.8z',
  circle: 'M9 11a3 3 0 1 0 0-6a3 3 0 1 0 0 6z M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6 M17 11a2.5 2.5 0 1 0 0-5 M21 20c0-2.6-1.6-4.8-4-5.6',
  yes: 'M5 12.5l4.5 4.5L19 7',
  no: 'M6 6l12 12 M18 6L6 18',
}

interface Props {
  icon: keyof typeof ICONS
  title: string
  hint: string
  /** выбранная из нескольких; undefined — просто кнопка */
  selected?: boolean
  onClick: () => void
}

/** Выбор в листе — ореховая плашка с латунными уголками и медальоном. */
export function ArtChoice({ icon, title, hint, selected, onClick }: Props) {
  return (
    <button type="button" className={`choice${selected ? ' on' : ''}`} aria-pressed={selected} onClick={onClick}>
      <i className="ci">
        <svg width="28" height="28" viewBox="0 0 24 24" fill="none" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d={ICONS[icon]} stroke="rgba(26,12,4,.8)" strokeWidth="1.5" />
          <path d={ICONS[icon]} stroke="#EFE2C2" strokeWidth="1.05" transform="translate(0 -.5)" />
        </svg>
      </i>
      <span className="ct">
        <b>{title}</b>
        <span>{hint}</span>
      </span>
    </button>
  )
}
