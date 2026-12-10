import { describe, expect, it } from 'vitest';
import { countsAsLand, filterByManaValues, manaCurve } from '../manaCurve';

const cards = [
  { name: 'Sol Ring', manaValue: 1, typeLine: 'Artifact', quantity: 1 },
  { name: 'Forest', manaValue: 0, typeLine: 'Basic Land — Forest', quantity: 10 },
  { name: 'Ornithopter', manaValue: 0, typeLine: 'Artifact Creature — Thopter', quantity: 1 },
  { name: 'Turntimber Symbiosis', manaValue: 7, typeLine: 'Sorcery // Land', layout: 'modal_dfc', quantity: 1 },
  { name: 'Brightclove Pathway', manaValue: 0, typeLine: 'Land // Land', layout: 'modal_dfc', quantity: 1 },
  { name: 'Llanowar Elves', manaValue: 1, typeLine: 'Creature — Elf Druid', quantity: 2 },
  { name: 'Maybe', manaValue: 3, typeLine: 'Instant', quantity: 1, includedInDeck: false },
];

describe('manaCurve', () => {
  it('counts copies per mana value without lands, filling gaps', () => {
    expect(manaCurve(cards, false)).toEqual([
      { manaValue: '0', count: 1 }, { manaValue: '1', count: 3 }, { manaValue: '2', count: 0 },
      { manaValue: '3', count: 0 }, { manaValue: '4', count: 0 }, { manaValue: '5', count: 0 },
      { manaValue: '6', count: 0 }, { manaValue: '7', count: 1 },
    ]);
  });

  it('counts lands when asked', () => {
    expect(manaCurve(cards, true)[0]).toEqual({ manaValue: '0', count: 12 });
  });

  it('is empty when there are no cards', () => {
    expect(manaCurve([], false)).toEqual([]);
  });
});

describe('countsAsLand', () => {
  it('treats a modal double-faced card as a land only when both faces are lands', () => {
    expect(countsAsLand({ typeLine: 'Land // Land', layout: 'modal_dfc' })).toBe(true);
    expect(countsAsLand({ typeLine: 'Sorcery // Land', layout: 'modal_dfc' })).toBe(false);
    expect(countsAsLand({ typeLine: 'Land // Creature — Vampire', layout: 'modal_dfc' })).toBe(false);
    expect(countsAsLand({ typeLine: 'Basic Land — Forest' })).toBe(true);
    expect(countsAsLand({ typeLine: 'Legendary Enchantment // Legendary Land', layout: 'transform' }))
      .toBe(false);
  });
});

describe('filterByManaValues', () => {
  it('lists every card when nothing is selected', () => {
    expect(filterByManaValues(cards, new Set(), false)).toBe(cards);
  });

  it('keeps cards at the selected mana values, leaving out lands unless shown', () => {
    const names = (list) => list.map((card) => card.name);
    expect(names(filterByManaValues(cards, new Set(['0', '7']), false)))
      .toEqual(['Ornithopter', 'Turntimber Symbiosis']);
    expect(names(filterByManaValues(cards, new Set(['0']), true)))
      .toEqual(['Forest', 'Ornithopter', 'Brightclove Pathway']);
  });
});
