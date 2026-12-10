import { cardTypesAcrossFaces } from './cardFormatting';

// Each card type's slot in the validated categorical palette. The pie lists
// types in this order so neighbouring slices keep the palette's tested
// colour-blind separation, and a type keeps its colour whatever else is in the
// deck. Kindred, and the rare types with no slot, share neutral greys.
export const CARD_TYPE_COLORS = {
  Creature: '#257de0', Instant: '#f47230', Sorcery: '#00b894', Artifact: '#f2a600',
  Enchantment: '#ee7fac', Land: '#008a17', Planeswalker: '#6a4ce2', Battle: '#ec4647',
  Kindred: '#8b948f',
};
const FALLBACK_COLOR = '#c4c9c4';
// The validated categorical palette, in slot order.
export const SERIES_PALETTE = Object.values(CARD_TYPE_COLORS).slice(0, 8);
export const NEUTRAL_COLOR = FALLBACK_COLOR;
const TYPE_ORDER = Object.keys(CARD_TYPE_COLORS);

export function cardTypeColor(type) {
  return CARD_TYPE_COLORS[type] || FALLBACK_COLOR;
}

// Turns counts keyed by card type into the pie's slices, as [{ type, count }]
// in palette order, leaving out types with no cards.
export function breakdownFromCounts(counts) {
  const rank = (type) => (TYPE_ORDER.includes(type) ? TYPE_ORDER.indexOf(type) : TYPE_ORDER.length);
  return Object.entries(counts || {}).filter(([, count]) => count > 0)
    .sort(([a], [b]) => rank(a) - rank(b) || a.localeCompare(b))
    .map(([type, count]) => ({ type, count }));
}

// Copies of each card type in the deck (maybeboard left out), as
// breakdownFromCounts gives them. A card with several types, on one face or
// across faces, counts once towards each of them.
export function cardTypeBreakdown(cards) {
  const counts = {};
  (cards || []).filter((card) => card.includedInDeck !== false).forEach((card) => {
    cardTypesAcrossFaces(card).forEach((type) => {
      counts[type] = (counts[type] || 0) + card.quantity;
    });
  });
  return breakdownFromCounts(counts);
}

// The cards with any of the selected types. With nothing selected every card
// is listed.
export function filterByCardTypes(cards, selected) {
  if (!selected.size) return cards || [];
  return (cards || []).filter((card) => cardTypesAcrossFaces(card).some((type) => selected.has(type)));
}
