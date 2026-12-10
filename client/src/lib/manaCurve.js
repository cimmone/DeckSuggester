import { cardTypes, formatManaValue } from './cardFormatting';

function faceIsLand(faceTypeLine) {
  return cardTypes({ typeLine: faceTypeLine.trim() }).includes('Land');
}

// A modal double-faced card counts as a land only when both of its faces are
// lands (e.g. the Pathways). One with a spell on either face is a spell, so it
// stays on the curve even when lands are left out. Any other card is a land
// when its front face is, so a creature that transforms into a land is not.
// Scryfall joins the faces' type lines with " // ".
export function countsAsLand(card) {
  const faces = (card.typeLine || '').split('//');
  if (card.layout === 'modal_dfc') return faces.every(faceIsLand);
  return faceIsLand(faces[0]);
}

// Whether a card belongs on the curve: it is in the deck (not the maybeboard)
// and, unless lands are shown, it is not a land.
export function onCurve(card, includeLands) {
  return card.includedInDeck !== false && (includeLands || !countsAsLand(card));
}

// Empty bars fill gaps in the curve up to this mana value. Past it only the
// mana values that have cards get bars, since the catalog has outliers such as
// Gleemax, at a million.
export const GAP_FILL_LIMIT = 16;

// Turns counts keyed by mana value into the curve's bars, as
// [{ manaValue, count }] in ascending order. Every whole mana value from 0 to
// the highest (up to GAP_FILL_LIMIT) gets a bar, so gaps in the curve show as
// empty bars rather than disappearing.
export function curveFromCounts(counts) {
  const byValue = new Map();
  Object.entries(counts || {}).forEach(([manaValue, count]) => {
    if (count > 0) byValue.set(Number(manaValue), count);
  });
  if (!byValue.size) return [];
  const highest = Math.min(Math.max(...byValue.keys()), GAP_FILL_LIMIT);
  for (let value = 0; value <= highest; value += 1) {
    if (!byValue.has(value)) byValue.set(value, 0);
  }
  return [...byValue].sort(([a], [b]) => a - b)
    .map(([manaValue, count]) => ({ manaValue: formatManaValue(manaValue), count }));
}

// Counts copies per mana value in the deck, as curveFromCounts gives them.
export function manaCurve(cards, includeLands) {
  const counts = {};
  (cards || []).filter((card) => onCurve(card, includeLands)).forEach((card) => {
    const value = formatManaValue(Number(card.manaValue) || 0);
    counts[value] = (counts[value] || 0) + card.quantity;
  });
  return curveFromCounts(counts);
}

// The cards to list when the given mana values are selected on the curve.
// With nothing selected every card is listed.
export function filterByManaValues(cards, selected, includeLands) {
  if (!selected.size) return cards || [];
  return (cards || []).filter((card) => selected.has(formatManaValue(Number(card.manaValue) || 0))
    && (includeLands || !countsAsLand(card)));
}
