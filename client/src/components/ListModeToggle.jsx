const MODES = [
  { value: 'build', label: 'Build', hint: 'Search every card with the filters' },
  { value: 'edit', label: 'Edit', hint: 'Filter the cards in this deck' },
];

// Switches the deck list between this deck's cards (edit) and the whole card
// catalog (build); the filters apply to whichever is shown.
export function ListModeToggle({ mode, onChange }) {
  return (
    <div className="list-mode-toggle" role="group" aria-label="Deck list mode">
      {MODES.map((option) => (
        <button key={option.value} type="button" title={option.hint}
          aria-pressed={mode === option.value} className={mode === option.value ? 'active' : ''}
          onClick={() => onChange(option.value)}>
          {option.label}
        </button>
      ))}
    </div>
  );
}
