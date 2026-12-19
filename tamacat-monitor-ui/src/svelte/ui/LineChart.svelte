<script lang="ts">
  import { SvelteSet } from 'svelte/reactivity';
  import { nearest, timeTicks, valueTicks, type Point, type Series } from './chart.ts';
  import { labels } from './labels.ts';

  /**
   * Lines over time. The pointer (or the arrow keys) reads the values of all series at one time; dragging
   * chooses a period. Colors follow the series order; from the 9th series on, the line pattern changes.
   */
  let { series, domain, formatY, base = 1000, height = 320, band = false, label, empty, locale, loading = false, onselect }: {
    series: Series[];
    /** the period shown, in epoch milliseconds */
    domain: [number, number];
    formatY: (v: number) => string;
    base?: 1000 | 1024;
    height?: number;
    /** draw the min - max range of the points behind the lines */
    band?: boolean;
    label: string;
    empty: string;
    locale: string;
    loading?: boolean;
    onselect?: (from: number, to: number) => void;
  } = $props();

  const COLORS = 8;
  const DASHES = [undefined, '7 4', '2 3'];
  const color = (i: number) => `var(--series-${(i % COLORS) + 1})`;
  const dash = (i: number) => DASHES[Math.floor(i / COLORS) % DASHES.length];

  let width = $state(600);
  const hidden = new SvelteSet<number>();
  let cursor = $state<number | null>(null);
  let drag = $state<{ from: number; to: number } | null>(null);
  let plot: SVGRectElement;

  const shown = $derived(series.map((s, i) => ({ ...s, i })).filter((s) => !hidden.has(s.i) && s.points.length > 0));
  const extent = $derived.by(() => {
    let lo = Infinity;
    let hi = -Infinity;
    for (const s of shown) {
      for (const p of s.points) {
        lo = Math.min(lo, band ? p.min ?? p.y : p.y);
        hi = Math.max(hi, band ? p.max ?? p.y : p.y);
      }
    }
    return lo <= hi ? [lo, hi] : null;
  });

  const yTicks = $derived(extent ? valueTicks(extent[0], extent[1], 5, base) : [0, 1]);
  const yTexts = $derived(yTicks.map(formatY));
  const left = $derived(Math.min(130, Math.max(...yTexts.map((s) => s.length)) * 7 + 14));
  const right = 14;
  const top = 10;
  const bottom = 24;
  const w = $derived(Math.max(50, width - left - right));
  const h = $derived(height - top - bottom);
  const px = $derived((x: number) => left + ((x - domain[0]) / (domain[1] - domain[0])) * w);
  const py = $derived((y: number) => top + h - ((y - yTicks[0]) / (yTicks.at(-1)! - yTicks[0])) * h);
  const xTicks = $derived(timeTicks(domain[0], domain[1], Math.max(2, Math.floor(w / 85))));

  function xText(x: number): string {
    const d = new Date(x);
    if (xTicks.unit === 'month') return d.toLocaleDateString(locale, { year: 'numeric', month: 'numeric' });
    const midnight = d.getHours() === 0 && d.getMinutes() === 0;
    return xTicks.unit === 'day' || midnight
      ? d.toLocaleDateString(locale, { month: 'numeric', day: 'numeric' })
      : d.toLocaleTimeString(locale, { hour: '2-digit', minute: '2-digit' });
  }

  const path = (points: Point[], y: (p: Point) => number) =>
    points.map((p, i) => `${i ? 'L' : 'M'}${px(p.x).toFixed(1)} ${py(y(p)).toFixed(1)}`).join('');
  const area = (points: Point[]) =>
    `${path(points, (p) => p.max ?? p.y)}L${path([...points].reverse(), (p) => p.min ?? p.y).slice(1)}Z`;

  /** all times with a value, for the pointer and the keyboard */
  const times = $derived([...new Set(shown.flatMap((s) => s.points.map((p) => p.x)))].sort((a, b) => a - b).map((x) => ({ x })));
  /** points at the cursor: the nearest one of each series, if it is within a few pixels */
  const reading = $derived.by(() => {
    if (cursor === null) return null;
    const x = cursor;
    const near = ((domain[1] - domain[0]) / w) * 12;
    const rows = shown.flatMap((s) => {
      const p = s.points[nearest(s.points, x)];
      return Math.abs(p.x - x) <= near ? [{ s, p }] : [];
    });
    return rows.length > 0 ? { x, rows } : null;
  });
  const timeText = $derived(reading ? new Date(reading.x).toLocaleString(locale) : '');
  const valueText = (s: Series, p: Point) =>
    s.format(p.y) + (band && p.min !== undefined && p.max !== undefined ? ` (${s.format(p.min)} – ${s.format(p.max)})` : '');

  function timeAt(e: PointerEvent): number {
    const r = plot.getBoundingClientRect();
    const f = Math.min(1, Math.max(0, (e.clientX - r.left) / r.width));
    return domain[0] + f * (domain[1] - domain[0]);
  }

  function onpointermove(e: PointerEvent) {
    const x = timeAt(e);
    cursor = times[nearest(times, x)]?.x ?? null;
    if (drag) drag.to = x;
  }

  function onpointerdown(e: PointerEvent) {
    if (!onselect || e.button !== 0 || e.pointerType === 'touch') return;
    plot.setPointerCapture(e.pointerId);
    const x = timeAt(e);
    drag = { from: x, to: x };
  }

  function onpointerup() {
    const d = drag;
    drag = null;
    if (!d || Math.abs(px(d.to) - px(d.from)) < 8) return;
    const [from, to] = d.from < d.to ? [d.from, d.to] : [d.to, d.from];
    // at least a minute, or the period would hold no value
    onselect?.(from, Math.max(to, from + 6e4));
  }

  function onkeydown(e: KeyboardEvent) {
    if (times.length === 0) return;
    const last = times.length - 1;
    const i = times.findIndex((t) => t.x === cursor);
    const next = { ArrowRight: i + 1, ArrowLeft: i < 0 ? last : i - 1, Home: 0, End: last }[e.key];
    if (next !== undefined) {
      e.preventDefault();
      cursor = times[Math.min(last, Math.max(0, next))].x;
    } else if (e.key === 'Escape') {
      cursor = null;
      drag = null;
    }
  }

  const toggle = (i: number) => (hidden.has(i) ? hidden.delete(i) : hidden.add(i));
</script>

<figure class:loading>
  <!-- the arrow keys move the reading line; its values are announced below -->
  <!-- svelte-ignore a11y_no_noninteractive_tabindex, a11y_no_noninteractive_element_interactions -->
  <div class="chart" style:height="{height}px" bind:clientWidth={width} tabindex="0" role="group" aria-label="{label}. {labels.chartHelp}" {onkeydown} onblur={() => (cursor = null)}>
    <svg {width} {height} aria-hidden="true">
      {#each yTicks as y, i (y)}
        <line class="grid" x1={left} x2={left + w} y1={py(y)} y2={py(y)} />
        {#if extent}<text x={left - 8} y={py(y)} dy="0.35em" text-anchor="end">{yTexts[i]}</text>{/if}
      {/each}
      {#each xTicks.ticks as x (x)}
        <line class="tick" x1={px(x)} x2={px(x)} y1={top + h} y2={top + h + 4} />
        <text x={px(x)} y={top + h + 17} text-anchor="middle">{xText(x)}</text>
      {/each}
      <line class="axis" x1={left} x2={left + w} y1={top + h} y2={top + h} />
      {#if band}{#each shown as s (s.i)}<path class="band" d={area(s.points)} style:fill={color(s.i)} />{/each}{/if}
      {#each shown as s (s.i)}
        <path class="line" d={path(s.points, (p) => p.y)} style:stroke={color(s.i)} stroke-dasharray={dash(s.i)} />
        {#if s.points.length === 1}<circle cx={px(s.points[0].x)} cy={py(s.points[0].y)} r="4" style:fill={color(s.i)} />{/if}
      {/each}
      {#if drag}<rect class="selection" x={Math.min(px(drag.from), px(drag.to))} y={top} width={Math.abs(px(drag.to) - px(drag.from))} height={h} />{/if}
      {#if reading}
        <line class="cursor" x1={px(reading.x)} x2={px(reading.x)} y1={top} y2={top + h} />
        {#each reading.rows as { s, p } (s.i)}<circle class="dot" cx={px(p.x)} cy={py(p.y)} r="4" style:fill={color(s.i)} />{/each}
      {/if}
      <!-- svelte-ignore a11y_no_static_element_interactions -->
      <rect bind:this={plot} class="hit" class:selectable={onselect} x={left} y={top} width={w} height={h}
        {onpointermove} {onpointerdown} {onpointerup} onpointercancel={() => (drag = null)} onpointerleave={() => { if (!drag) cursor = null; }} />
    </svg>
    {#if reading}
      {@const x = px(reading.x)}
      <div class="tip" class:flip={x > left + w / 2} style:left="{x}px">
        <div class="muted">{timeText}</div>
        <table>
          <tbody>
            {#each reading.rows as { s, p } (s.i)}
              <tr>
                <td><svg width="14" height="8"><line x1="0" x2="14" y1="4" y2="4" style:stroke={color(s.i)} stroke-dasharray={dash(s.i)} /></svg></td>
                <td class="value">{valueText(s, p)}</td>
                <td class="name">{s.name}</td>
              </tr>
            {/each}
          </tbody>
        </table>
      </div>
    {/if}
    {#if !extent && !loading}<div class="empty muted">{empty}</div>{/if}
  </div>
  <div class="sr-only" aria-live="polite">{#if reading}{timeText}: {reading.rows.map(({ s, p }) => `${s.name} ${valueText(s, p)}`).join(', ')}{/if}</div>
  {#if series.length > 1}
    <figcaption>
      {#each series as s, i (i)}
        <button type="button" class="ghost" aria-pressed={!hidden.has(i)} onclick={() => toggle(i)}>
          <svg width="18" height="8" aria-hidden="true"><line x1="0" x2="18" y1="4" y2="4" style:stroke={color(i)} stroke-dasharray={dash(i)} /></svg>{s.name}
        </button>
      {/each}
    </figcaption>
  {/if}
</figure>

<style>
  figure {
    margin: 0;
  }
  .loading .chart {
    opacity: 0.55;
  }
  .chart {
    position: relative;
    min-width: 0;
    border-radius: 6px;
  }
  svg {
    display: block;
    flex: none;
  }
  .chart > svg {
    /* the width follows the box; without this the old width would keep it from shrinking */
    position: absolute;
    overflow: visible;
    user-select: none;
  }
  text {
    font-size: 11px;
    fill: var(--fg-3);
    font-variant-numeric: tabular-nums;
  }
  .grid {
    stroke: var(--border);
  }
  .axis,
  .tick {
    stroke: var(--border-strong);
  }
  .line,
  .tip line,
  figcaption line {
    fill: none;
    stroke-width: 2;
    stroke-linejoin: round;
  }
  .band {
    opacity: 0.16;
  }
  .cursor {
    stroke: var(--fg-3);
  }
  .dot {
    stroke: var(--surface);
    stroke-width: 2;
  }
  .selection {
    fill: var(--accent);
    opacity: 0.15;
  }
  .hit {
    fill: transparent;
  }
  .hit.selectable {
    cursor: crosshair;
  }
  .tip {
    position: absolute;
    top: 12px;
    z-index: 4;
    width: max-content;
    max-width: 60%;
    padding: 6px 10px;
    border: 1px solid var(--border-strong);
    border-radius: 6px;
    background: var(--surface);
    box-shadow: var(--shadow-pop);
    font-size: var(--fs-s);
    pointer-events: none;
    translate: 12px 0;
  }
  .tip.flip {
    translate: calc(-100% - 12px) 0;
  }
  .tip td {
    padding: 0 8px 0 0;
  }
  .value {
    font-weight: 650;
    white-space: nowrap;
    font-variant-numeric: tabular-nums;
  }
  .name {
    color: var(--fg-2);
    overflow-wrap: anywhere;
  }
  .empty {
    position: absolute;
    inset: 0;
    display: grid;
    place-items: center;
    pointer-events: none;
  }
  figcaption {
    display: flex;
    flex-wrap: wrap;
    gap: 2px;
    margin-top: 6px;
  }
  figcaption button {
    padding: 2px 8px;
    font-size: var(--fs-s);
    white-space: normal;
    text-align: start;
  }
  figcaption button[aria-pressed='false'] {
    opacity: 0.45;
    text-decoration: line-through;
  }
</style>
