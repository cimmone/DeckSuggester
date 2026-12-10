import { describe, expect, it } from 'vitest';
import { subtypesByType } from '../cardFormatting';
import { MAX_SUBTYPES, filterBySubtypes, subtypeBreakdown, subtypeSlicesFromCounts } from '../subtypeBreakdown';

describe('subtypesByType', () => {
  it('gives each subtype to the card type it belongs to', () => {
    expect(subtypesByType({ typeLine: 'Legendary Creature — Elf Druid' })).toEqual({ Creature: ['Elf', 'Druid'] });
    expect(subtypesByType({ typeLine: 'Artifact Creature — Golem' })).toEqual({ Creature: ['Golem'] });
    expect(subtypesByType({ typeLine: 'Artifact — Equipment' })).toEqual({ Artifact: ['Equipment'] });
    expect(subtypesByType({ typeLine: 'Artifact Creature — Equipment Dog' }))
      .toEqual({ Artifact: ['Equipment'], Creature: ['Dog'] });
    expect(subtypesByType({ typeLine: 'Kindred Instant — Elf' })).toEqual({ Kindred: ['Elf'] });
    expect(subtypesByType({ typeLine: 'Land Creature — Forest Dryad' }))
      .toEqual({ Land: ['Forest'], Creature: ['Dryad'] });
    expect(subtypesByType({ typeLine: 'Land — Urza’s Tower'.replace('’', "'") }))
      .toEqual({ Land: ["Urza's", 'Tower'] });
    expect(subtypesByType({ typeLine: 'Legendary Creature — Time Lord Doctor' }))
      .toEqual({ Creature: ['Time Lord', 'Doctor'] });
  });

  it('reads every face', () => {
    expect(subtypesByType({ typeLine: 'Creature — Giant // Instant — Adventure' }))
      .toEqual({ Creature: ['Giant'], Instant: ['Adventure'] });
    expect(subtypesByType({ typeLine: 'Instant // Sorcery' })).toEqual({});
  });
});

const cards = [
  { name: 'Llanowar Elves', typeLine: 'Creature — Elf Druid', quantity: 2 },
  { name: 'Elvish Mystic', typeLine: 'Creature — Elf Druid', quantity: 1 },
  { name: 'Wood Elves', typeLine: 'Creature — Elf Scout', quantity: 1 },
  { name: 'Forest', typeLine: 'Basic Land — Forest', quantity: 9 },
  { name: 'Maybe', typeLine: 'Creature — Elf', quantity: 1, includedInDeck: false },
];

describe('subtypeBreakdown', () => {
  it('counts copies of each subtype of the chosen type, most common first', () => {
    expect(subtypeBreakdown(cards, 'Creature')).toEqual([
      { subtype: 'Elf', count: 4 }, { subtype: 'Druid', count: 3 }, { subtype: 'Scout', count: 1 },
    ]);
    expect(subtypeBreakdown(cards, 'Land')).toEqual([{ subtype: 'Forest', count: 9 }]);
  });

  it('keeps only the most common subtypes', () => {
    const counts = Object.fromEntries(Array.from({ length: 150 }, (_, i) => [`T${i}`, i + 1]));
    const slices = subtypeSlicesFromCounts(counts);
    expect(slices).toHaveLength(MAX_SUBTYPES);
    expect(slices[0]).toEqual({ subtype: 'T149', count: 150 });
  });
});

describe('filterBySubtypes', () => {
  it('keeps cards with any selected subtype', () => {
    expect(filterBySubtypes(cards, new Set())).toBe(cards);
    expect(filterBySubtypes(cards, new Set(['Scout', 'Forest'])).map((card) => card.name))
      .toEqual(['Wood Elves', 'Forest']);
  });
});
