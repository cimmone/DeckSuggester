const KNOWN_TYPES = new Set([
  'Artifact', 'Battle', 'Conspiracy', 'Creature', 'Dungeon', 'Enchantment',
  'Instant', 'Kindred', 'Land', 'Phenomenon', 'Plane', 'Planeswalker',
  'Scheme', 'Sorcery', 'Vanguard',
]);

export function formatManaValue(value) {
  return Number(value).toString();
}

export function cardColors(card) {
  return card.colors?.length ? card.colors : ['Colorless'];
}

export function cardTypes(card) {
  const words = (card.typeLine || '').split(/[—-]/, 1)[0].trim().split(/\s+/);
  const found = words.filter((word) => KNOWN_TYPES.has(word));
  return found.length ? found : [card.typeLine ? 'Other' : 'Unknown'];
}

// The card types of every face of a split, adventure or double-faced card
// (e.g. "Instant // Sorcery" -> Instant and Sorcery). Scryfall joins the faces'
// type lines with " // "; each face's sub-types and super-types are dropped.
export function cardTypesAcrossFaces(card) {
  const faces = (card.typeLine || '').split('//');
  const types = faces.flatMap((face) => cardTypes({ typeLine: face.trim() }));
  const known = types.filter((type) => KNOWN_TYPES.has(type));
  return [...new Set(known.length ? known : [card.typeLine ? 'Other' : 'Unknown'])];
}

// The card types that have subtypes, in the subtype chart's dropdown order.
export const TYPES_WITH_SUBTYPES = [
  'Creature', 'Artifact', 'Enchantment', 'Land', 'Planeswalker', 'Instant', 'Sorcery', 'Battle', 'Kindred',
];

// Subtypes that belong to a card type other than Creature, from the
// comprehensive rules. On a face with several types, such as
// "Artifact Creature — Golem", each subtype goes to the type whose list has
// it; any other subtype goes to Creature and Kindred, which share the creature
// types, or, on a face with neither, to all of the face's types.
// Keep in step with CardTypes.java.
const SPELL_SUBTYPES = ['Adventure', 'Arcane', 'Chorus', 'Lesson', 'Omen', 'Trap'];
const SUBTYPES_OF = {
  Artifact: ['Attraction', 'Blood', 'Bobblehead', 'Clue', 'Contraption', 'Equipment', 'Food',
    'Fortification', 'Gold', 'Incubator', 'Infinity', 'Junk', 'Lander', 'Map', 'Powerstone',
    'Spacecraft', 'Stone', 'Treasure', 'Vehicle'],
  Enchantment: ['Aura', 'Background', 'Cartouche', 'Case', 'Class', 'Curse', 'Role', 'Room', 'Rune',
    'Saga', 'Shard', 'Shrine'],
  Land: ['Cave', 'Desert', 'Forest', 'Gate', 'Island', 'Lair', 'Locus', 'Mine', 'Mountain', 'Plains',
    'Planet', 'Power-Plant', 'Sphere', 'Swamp', 'Tower', 'Town', "Urza's"],
  Instant: SPELL_SUBTYPES,
  Sorcery: SPELL_SUBTYPES,
  Battle: ['Siege'],
};
// Subtypes written as more than one word.
const MULTI_WORD_SUBTYPES = ['Time Lord'];

function splitSubtypes(text) {
  const words = [];
  let rest = text.trim();
  while (rest) {
    const multi = MULTI_WORD_SUBTYPES.find((name) => rest === name || rest.startsWith(`${name} `));
    const word = multi || rest.split(/\s+/, 1)[0];
    words.push(word);
    rest = rest.slice(word.length).trim();
  }
  return words;
}

// Each card type's subtypes across all of a card's faces, as { type: [subtypes] }.
export function subtypesByType(card) {
  const byType = {};
  (card.typeLine || '').split('//').forEach((face) => {
    const [left, right] = face.split('—');
    if (!right) return;
    const types = cardTypes({ typeLine: left.trim() }).filter((type) => KNOWN_TYPES.has(type));
    const creatureTypes = types.filter((type) => type === 'Creature' || type === 'Kindred');
    splitSubtypes(right).forEach((subtype) => {
      const owners = types.filter((type) => SUBTYPES_OF[type]?.includes(subtype));
      const targets = owners.length ? owners : creatureTypes.length ? creatureTypes : types;
      targets.forEach((type) => {
        byType[type] = byType[type] || [];
        if (!byType[type].includes(subtype)) byType[type].push(subtype);
      });
    });
  });
  return byType;
}

// Every subtype on any face of a card, whatever its card type.
export function allSubtypes(card) {
  return [...new Set(Object.values(subtypesByType(card)).flat())];
}

// Everything to the right of the em/en dash on a Magic type line is the card's
// sub-type(s) (e.g. "Legendary Creature — Elf Wizard" -> "Elf Wizard").
export function cardSubType(card) {
  const parts = (card.typeLine || '').split(/[—]/);
  return parts.length > 1 ? parts[1].trim() : '';
}

export function primaryCardType(card) {
  return cardTypes(card)[0] || '';
}

// Power / toughness are only meaningful for creatures. When absent we fall back
// to the card name so non-creatures sort predictably alongside creatures.
export function creaturePower(card) {
  const value = card.power;
  return value === undefined || value === null || value === '' ? null : value;
}

export function creatureToughness(card) {
  const value = card.toughness;
  return value === undefined || value === null || value === '' ? null : value;
}

export function releaseDate(card) {
  return card.releasedAt || card.releaseDate || '';
}
