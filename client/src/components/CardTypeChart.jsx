import { useEffect, useRef } from 'react';
import Highcharts from 'highcharts';
import { cardTypeColor } from '../lib/cardTypeBreakdown';

const DIMMED_COLOR = '#e3e3db';

// Donut of how many cards have each card type. Clicking a slice toggles that
// type in `selected`; while any type is selected the other slices fade.
// The legend names every slice with its count, so no type relies on colour.
export function CardTypeChart({ breakdown, selected, onToggle, emptyText = 'No cards to chart' }) {
  const chartElement = useRef(null);

  useEffect(() => {
    if (!chartElement.current || !breakdown.length) return undefined;
    const anySelected = selected.size > 0;
    const chart = Highcharts.chart(chartElement.current, {
      chart: {
        type: 'pie', backgroundColor: 'transparent', height: 260,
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
        align: 'right', verticalAlign: 'middle', layout: 'vertical',
        labelFormat: '{name} <span style="color:#8b948f">{y}</span>',
        itemStyle: { color: '#52605a', fontSize: '12px', fontWeight: '500' },
        itemHoverStyle: { color: '#16251f' },
        // Legend clicks filter the list like slice clicks, rather than hiding the slice.
        events: { itemClick(event) { event.preventDefault(); onToggle(event.legendItem.name); } },
      },
      plotOptions: {
        pie: {
          cursor: 'pointer', borderColor: '#fbfaf5', borderWidth: 2, innerSize: '56%',
          showInLegend: true, dataLabels: { enabled: false },
          point: { events: { click() { onToggle(this.name); } } },
        },
      },
      series: [{
        name: 'Cards',
        data: breakdown.map(({ type, count }) => ({
          name: type, y: count,
          color: anySelected && !selected.has(type) ? DIMMED_COLOR : cardTypeColor(type),
        })),
      }],
    });
    return () => chart.destroy();
  }, [breakdown, selected, onToggle]);

  if (!breakdown.length) return <div className="chart-empty deck-chart-empty">{emptyText}</div>;
  return <div ref={chartElement} aria-label="Card types pie chart" />;
}
