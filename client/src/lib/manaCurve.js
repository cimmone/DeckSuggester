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

// Counts copies per mana value, as [{ manaValue, count }] in ascending order.
// Every whole mana value from 0 to the highest gets a bar, so gaps in the
// curve show as empty bars rather than disappearing.
export function manaCurve(cards, includeLands) {
  const counts = new Map();
  (cards || []).filter((card) => onCurve(card, includeLands)).forEach((card) => {
    const value = Number(card.manaValue) || 0;
    counts.set(value, (counts.get(value) || 0) + card.quantity);
  });
  if (!counts.size) return [];
  const highest = Math.max(...counts.keys());
  for (let value = 0; value <= highest; value += 1) {
    if (!counts.has(value)) counts.set(value, 0);
  }
  return [...counts].sort(([a], [b]) => a - b)
    .map(([manaValue, count]) => ({ manaValue: formatManaValue(manaValue), count }));
}

// The cards to list when the given mana values are selected on the curve.
// With nothing selected every card is listed.
export function filterByManaValues(cards, selected, includeLands) {
  if (!selected.size) return cards || [];
  return (cards || []).filter((card) => selected.has(formatManaValue(Number(card.manaValue) || 0))
    && (includeLands || !countsAsLand(card)));
}
