import { allSubtypes, subtypesByType } from './cardFormatting';

export const MAX_SUBTYPES = 100;

// Turns counts keyed by subtype into the pie's slices, as [{ subtype, count }],
// most common first (then alphabetically), keeping the top MAX_SUBTYPES.
export function subtypeSlicesFromCounts(counts) {
  return Object.entries(counts || {}).filter(([, count]) => count > 0)
    .sort(([a, countA], [b, countB]) => countB - countA || a.localeCompare(b))
    .slice(0, MAX_SUBTYPES)
    .map(([subtype, count]) => ({ subtype, count }));
}

// Copies in the deck (maybeboard left out) of each subtype of the given card
// type, as subtypeSlicesFromCounts gives them.
export function subtypeBreakdown(cards, cardType) {
  const counts = {};
  (cards || []).filter((card) => card.includedInDeck !== false).forEach((card) => {
    (subtypesByType(card)[cardType] || []).forEach((subtype) => {
      counts[subtype] = (counts[subtype] || 0) + card.quantity;
    });
  });
  return subtypeSlicesFromCounts(counts);
}

// The cards with any of the selected subtypes. With nothing selected every
// card is listed.
export function filterBySubtypes(cards, selected) {
  if (!selected.size) return cards || [];
  return (cards || []).filter((card) => allSubtypes(card).some((subtype) => selected.has(subtype)));
}
