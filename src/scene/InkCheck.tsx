/** Галочка пером на бумаге (PaperCheck в PaperControls.kt). */
export function InkCheck({ label, on, onToggle }: { label: string; on: boolean; onToggle: () => void }) {
  return (
    <button type="button" className="inkcheck" role="checkbox" aria-checked={on} onClick={onToggle}>
      <svg width="30" height="30" viewBox="0 0 30 30" fill="none" stroke="#2A1A3E" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M4.2 6.6C12 5.4 18.6 6 25.2 5.7C25.5 12.6 24.9 19.2 25.5 25.8C18 26.1 11.4 25.5 4.5 26.1C3.9 19.2 4.8 12.6 3.9 6" strokeOpacity=".75" strokeWidth="1.6" />
        <path className="tick" d="M6.6 15Q10.2 18 13.2 23.4Q18.6 11.4 30.6 .6" strokeWidth="2.6" pathLength="1" />
      </svg>
      <span>{label}</span>
    </button>
  )
}
