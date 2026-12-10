import { useId } from 'react';

// The deck editor's search box. Its query filters the card list below, in
// Lucene syntax with Scryfall's field names; `error` explains a query the
// server couldn't run.
export function CardSearchBox({ value, onChange, error }) {
  const hintId = useId();
  return (
    <div className="card-search-box">
      <input type="search" value={value} placeholder="Search by name" aria-label="Search cards"
        autoComplete="off" spellCheck={false} aria-describedby={hintId} aria-invalid={Boolean(error)}
        onChange={(event) => onChange(event.target.value)} />
      <p id={hintId} className={error ? 'card-search-error' : 'card-search-hint'} role={error ? 'alert' : undefined}>
        {error || (
          <>
            Words search card names; <code>o:</code> searches rules text, as in <code>o:flying</code> or{' '}
            <code>o:"draw a card"</code>. Every term must match; use <code>OR</code>, <code>-</code> to
            exclude, and parentheses to group.
          </>
        )}
      </p>
    </div>
  );
}
