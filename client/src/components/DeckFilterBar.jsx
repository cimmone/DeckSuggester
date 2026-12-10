// The filters narrowing the deck list, each as a chip that clears just that
// filter, plus a button that clears them all. Renders nothing when the list
// is unfiltered. `filters` is [{ key, label, onClear }].
export function DeckFilterBar({ filters, onReset }) {
  if (!filters.length) return null;
  return (
    <div className="deck-filter-bar" role="group" aria-label="Deck list filters">
      {filters.map((filter) => (
        <button key={filter.key} type="button" className="deck-filter-chip"
          aria-label={`Clear filter: ${filter.label}`} onClick={filter.onClear}>
          {filter.label} <b aria-hidden="true">×</b>
        </button>
      ))}
      <button type="button" className="small-button" onClick={onReset}>Reset filters</button>
    </div>
  );
}
