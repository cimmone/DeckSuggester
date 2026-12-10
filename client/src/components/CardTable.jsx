import { useMemo, useRef, useState } from 'react';
import { API_BASE } from '../lib/api';
import { creaturePower, creatureToughness, formatManaValue, releaseDate } from '../lib/cardFormatting';
import { sortCards } from '../lib/sorting';
import { useInView } from '../lib/useInView';
import { CardImage } from './CardImage';

const CARD_PREVIEW_WIDTH = 250;
const CARD_PREVIEW_ASPECT_RATIO = 88 / 63; // Standard Magic card height:width ratio
const CARD_PREVIEW_MARGIN = 12;

// The full-size picture of a card that opens beside whatever `anchorRef`
// points at (its name, or its thumbnail) while that is hovered or focused.
function useCardPreview(card) {
  const anchorRef = useRef(null);
  const [previewStyle, setPreviewStyle] = useState(null);
  const hasImage = Boolean(card.matchedScryfallCard && card.scryfallId);

  function show() {
    if (!hasImage || !anchorRef.current) return;
    const rect = anchorRef.current.getBoundingClientRect();
    const previewHeight = CARD_PREVIEW_WIDTH * CARD_PREVIEW_ASPECT_RATIO;

    // Center the preview on the row, but clamp it inside the viewport so it is
    // never cut off — including when the row sits near the top of the page,
    // where anchoring purely below/above the row would push it off-screen.
    const maxTop = Math.max(window.innerHeight - previewHeight - CARD_PREVIEW_MARGIN,
      CARD_PREVIEW_MARGIN);
    const idealTop = rect.top + rect.height / 2 - previewHeight / 2;
    const top = Math.min(Math.max(idealTop, CARD_PREVIEW_MARGIN), maxTop);

    const spaceOnRight = window.innerWidth - rect.right;
    const idealLeft = spaceOnRight >= CARD_PREVIEW_WIDTH + CARD_PREVIEW_MARGIN
      ? rect.right + CARD_PREVIEW_MARGIN
      : rect.left - CARD_PREVIEW_WIDTH - CARD_PREVIEW_MARGIN;
    const maxLeft = Math.max(window.innerWidth - CARD_PREVIEW_WIDTH - CARD_PREVIEW_MARGIN,
      CARD_PREVIEW_MARGIN);
    const left = Math.min(Math.max(idealLeft, CARD_PREVIEW_MARGIN), maxLeft);

    setPreviewStyle({ top, left });
  }

  function hide() {
    setPreviewStyle(null);
  }

  const preview = previewStyle && (
    <span className="card-preview" role="tooltip"
      style={{ top: `${previewStyle.top}px`, left: `${previewStyle.left}px` }}>
      <CardImage src={`${API_BASE}/cards/${encodeURIComponent(card.scryfallId)}/image`} alt={card.name} />
    </span>
  );
  return { anchorRef, hasImage, show, hide, preview };
}

function CardName({ card, onChoosePrinting }) {
  const { anchorRef, hasImage, show, hide, preview } = useCardPreview(card);
  const canChoosePrinting = Boolean(hasImage && onChoosePrinting);

  function choosePrinting() {
    hide();
    onChoosePrinting(card);
  }

  return (
    <span ref={anchorRef} className={`card-name${hasImage ? ' has-image' : ''}${canChoosePrinting ? ' choosable' : ''}`}
      tabIndex={hasImage ? 0 : undefined}
      role={canChoosePrinting ? 'button' : undefined}
      title={canChoosePrinting ? 'Choose a printing' : undefined}
      onClick={canChoosePrinting ? choosePrinting : undefined}
      onKeyDown={canChoosePrinting ? (event) => {
        if (event.key === 'Enter' || event.key === ' ') {
          event.preventDefault();
          choosePrinting();
        }
      } : undefined}
      onMouseEnter={show} onMouseLeave={hide}
      onFocus={show} onBlur={hide}>
      <strong>{card.name}</strong>
      {preview}
    </span>
  );
}

// How far below the screen a thumbnail starts loading, so it is usually ready
// by the time it scrolls into view without fetching rows far down the list.
const THUMBNAIL_LOAD_MARGIN = '100px';

// A small picture of the card beside its name, which opens the full-size
// preview while hovered. It is decorative (the name beside it carries the
// card's identity and its own preview for keyboard users), so it has no alt
// text. It fetches its image only once it scrolls within THUMBNAIL_LOAD_MARGIN
// of the screen; until then it shows the loading placeholder.
function CardThumbnail({ card }) {
  const { anchorRef, hasImage, show, hide, preview } = useCardPreview(card);
  const inView = useInView(anchorRef, THUMBNAIL_LOAD_MARGIN);
  if (!hasImage) return <span className="card-thumb is-empty" />;
  return (
    <span ref={anchorRef} className="card-thumb" onMouseEnter={show} onMouseLeave={hide}>
      {inView
        ? <CardImage src={`${API_BASE}/cards/${encodeURIComponent(card.scryfallId)}/image?size=small`} alt="" />
        : <span className="card-image is-loading" />}
      {preview}
    </span>
  );
}

const CARD_COLUMNS = [
  { key: 'name', label: 'Name', sort: 'name', className: 'col-name' },
  { key: 'cardType', label: 'Card Type', sort: 'cardType', className: 'col-type' },
  { key: 'manaValue', label: 'Mana Value', sort: 'manaValue', className: 'col-mv' },
  { key: 'power', label: 'Power', sort: 'power', className: 'col-pt' },
  { key: 'toughness', label: 'Toughness', sort: 'toughness', className: 'col-pt' },
  { key: 'releaseDate', label: 'Release Date', sort: 'releaseDate', className: 'col-date' },
];

function SortableHeader({ columns, sort, onSort, editable, addOnly }) {
  return (
    <thead>
      <tr>
        <th className="col-qty" scope="col">{addOnly ? 'In deck' : 'Qty'}</th>
        {columns.map((column) => {
          const active = sort.key === column.sort;
          const arrow = active ? (sort.direction === 'asc' ? ' ▲' : ' ▼') : '';
          return (
            <th key={column.key} scope="col" className={column.className}>
              <button type="button" className={`sort-header${active ? ' active' : ''}`}
                onClick={() => onSort(column.sort)}
                aria-label={`Sort by ${column.label}`}>
                {column.label}{arrow}
              </button>
            </th>
          );
        })}
        {(editable || addOnly) && <th className="col-edit" scope="col">{addOnly ? 'Add' : 'Edit'}</th>}
      </tr>
    </thead>
  );
}

// `editable` gives each row remove and add buttons; `addOnly` just an add
// button, for cards that are not (necessarily) in the deck, with the Qty
// column showing how many copies the deck has. `thumbnails` puts a small
// picture of each card beside its name.
export function CardTable({ cards, editable, addOnly, thumbnails, onAddCard, onRemove, onChoosePrinting }) {
  const [sort, setSort] = useState({ key: 'name', direction: 'asc' });

  const sorted = useMemo(
    () => sortCards(cards || [], sort.key, sort.direction),
    [cards, sort.key, sort.direction],
  );

  function toggleSort(key) {
    setSort((current) => (current.key === key
      ? { key, direction: current.direction === 'asc' ? 'desc' : 'asc' }
      : { key, direction: 'asc' }));
  }

  return (
    <table className="card-table">
      <SortableHeader columns={CARD_COLUMNS} sort={sort} onSort={toggleSort} editable={editable}
        addOnly={addOnly} />
      <tbody>
        {sorted.map((card, index) => (
          <tr className="card-row" key={`${card.scryfallId || card.name}-${index}`}>
            <td className="col-qty quantity">
              {addOnly && !card.quantity ? '—' : `${card.quantity}×`}
            </td>
            <td className="col-name">
              <span className={thumbnails ? 'card-name-cell with-thumbnail' : 'card-name-cell'}>
                {thumbnails && <CardThumbnail card={card} />}
                <span>
                  <CardName card={card} onChoosePrinting={onChoosePrinting} />
                  {!card.matchedScryfallCard && <span className="unmatched"> Not in Scryfall</span>}
                </span>
              </span>
            </td>
            <td className="col-type">{card.typeLine || 'Unknown type'}</td>
            <td className="col-mv mana-value">{formatManaValue(card.manaValue)}</td>
            <td className="col-pt">{creaturePower(card) ?? '—'}</td>
            <td className="col-pt">{creatureToughness(card) ?? '—'}</td>
            <td className="col-date">{releaseDate(card) || '—'}</td>
            {addOnly && (
              <td className="col-edit">
                <button type="button" className="pill-button add"
                  title={`Add ${card.name} to the deck`}
                  onClick={() => onAddCard(card.name)}>+</button>
              </td>
            )}
            {editable && (
              <td className="col-edit">
                <button type="button" className="pill-button remove"
                  title={`Remove one ${card.name}`}
                  onClick={() => onRemove(card)}>−</button>
                <button type="button" className="pill-button add"
                  title={`Add another ${card.name}`}
                  onClick={() => onAddCard(card.name)}>+</button>
              </td>
            )}
          </tr>
        ))}
      </tbody>
    </table>
  );
}
