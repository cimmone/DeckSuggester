import { useEffect, useRef } from 'react';
import Highcharts from 'highcharts';
import { NEUTRAL_COLOR, SERIES_PALETTE } from '../lib/cardTypeBreakdown';
import { TYPES_WITH_SUBTYPES } from '../lib/cardFormatting';

const DIMMED_COLOR = '#e3e3db';

// Donut of the most common subtypes of one card type, chosen from a dropdown.
// Clicking a slice or legend entry toggles that subtype in `selected`. There
// can be up to 100 slices, more than any palette can tell apart, so the eight
// largest take the palette's colours and the rest share a neutral grey; the
// paged legend and the tooltips name every slice with its count.
export function SubtypeChart({ cardType, onCardTypeChange, slices, selected, onToggle,
  emptyText = 'No subtypes to chart' }) {
  const chartElement = useRef(null);

  useEffect(() => {
    if (!chartElement.current || !slices.length) return undefined;
    const anySelected = selected.size > 0;
    const chart = Highcharts.chart(chartElement.current, {
      chart: {
        type: 'pie', backgroundColor: 'transparent', height: 300,
        style: { fontFamily: 'Inter, ui-sans-serif, system-ui, sans-serif' },
      },
      title: { text: undefined },
      credits: { enabled: false },
      accessibility: { enabled: false },
      tooltip: {
        headerFormat: '', pointFormat: '{point.name}: <b>{point.y}</b> cards',
        backgroundColor: '#15231f', borderWidth: 0, borderRadius: 10,
        style: { color: '#f8f5ec' },
      },
      legend: {
        align: 'right', verticalAlign: 'middle', layout: 'horizontal', width: '58%',
        itemWidth: 150, maxHeight: 270,
        labelFormat: '{name} <span style="color:#8b948f">{y}</span>',
        itemStyle: { color: '#52605a', fontSize: '12px', fontWeight: '500', textOverflow: 'ellipsis' },
        itemHoverStyle: { color: '#16251f' },
        navigation: { activeColor: '#174b38', inactiveColor: '#c4c9c4', style: { color: '#52605a' } },
        // Legend clicks filter the list like slice clicks, rather than hiding the slice.
        events: { itemClick(event) { event.preventDefault(); onToggle(event.legendItem.name); } },
      },
      plotOptions: {
        pie: {
          cursor: 'pointer', borderColor: '#fbfaf5', borderWidth: 2, innerSize: '56%',
          center: ['20%', '50%'], size: '85%',
          showInLegend: true, dataLabels: { enabled: false },
          point: { events: { click() { onToggle(this.name); } } },
        },
      },
      series: [{
        name: 'Cards',
        data: slices.map(({ subtype, count }, index) => {
          const color = SERIES_PALETTE[index] || NEUTRAL_COLOR;
          return { name: subtype, y: count, color: anySelected && !selected.has(subtype) ? DIMMED_COLOR : color };
        }),
      }],
    });
    return () => chart.destroy();
  }, [slices, selected, onToggle]);

  return (
    <>
      <label className="subtype-select">
        Subtypes of
        <select value={cardType} onChange={(event) => onCardTypeChange(event.target.value)}>
          {TYPES_WITH_SUBTYPES.map((type) => <option key={type} value={type}>{type}</option>)}
        </select>
      </label>
      {slices.length
        ? <div ref={chartElement} aria-label={`${cardType} subtypes pie chart`} />
        : <div className="chart-empty subtype-chart-empty">{emptyText}</div>}
    </>
  );
}
