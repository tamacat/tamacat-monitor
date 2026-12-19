<script lang="ts" generics="T">
  import { untrack, type Snippet } from 'svelte';
  import Icon from './Icon.svelte';
  import Menu from './Menu.svelte';
  import Modal from './Modal.svelte';
  import Pagination from './Pagination.svelte';
  import Popover from './Popover.svelte';
  import Spinner from './Spinner.svelte';
  import { fill, labels } from './labels.ts';
  import {
    applyFilter, applySort, choices, emptyFilter, filterText, isFiltered, mergePrefs, readStore, writeStore,
    type Column, type ColumnFilter, type Filter, type Prefs, type Sort,
  } from './table.ts';

  /**
   * A list filling the height it is given: keyword and per-column filters with saved sets, sorting, column
   * widths, paging and preferences. Works in the browser on the rows it gets; what the user sets up is kept
   * per table in localStorage.
   */
  let { tableId, rows, columns, key, loading = false, empty, defaultSort, toolbar, selected, onselect }: {
    tableId: string;
    rows: readonly T[];
    columns: Column<T>[];
    key: (row: T) => string;
    loading?: boolean;
    /** shown instead of rows when there are none */
    empty: string;
    defaultSort?: Sort;
    /** conditions and commands above the table */
    toolbar?: Snippet;
    /** keys of the selected rows; rows can be selected when given */
    selected?: string[];
    onselect?: (keys: string[]) => void;
  } = $props();

  const DEFAULT_WIDTH = 160;
  const MIN_WIDTH = 60;
  const SELECT_WIDTH = 34;
  const prefsKey = untrack(() => `tmon.table.${tableId}`);
  const setsKey = untrack(() => `tmon.filters.v2.${tableId}`);

  let prefs = $state<Prefs>(untrack(() => mergePrefs(readStore<Partial<Prefs> | null>(prefsKey, null), columns)));
  let sort = $state<Sort | null>(untrack(() => defaultSort ?? null));
  let filter = $state<Filter>(emptyFilter());
  let sets = $state<{ name: string; filter: Filter }[]>(readStore(setsKey, []));
  let setName = $state<string | null>(null);
  let page = $state(0);
  let dialog = $state<'prefs' | 'save' | 'delete' | null>(null);
  let draft = $state<Prefs | null>(null);
  let newName = $state('');

  const byId = $derived(new Map(columns.map((c) => [c.id, c])));
  const shown = $derived(prefs.contentDisplay.flatMap((d) => {
    const c = byId.get(d.id);
    return c && (d.visible || c.rowHeader) ? [c] : [];
  }));
  const filtered = $derived(applyFilter(rows, columns, filter));
  const sorted = $derived(applySort(filtered, columns, sort));
  const pages = $derived(Math.max(1, Math.ceil(sorted.length / prefs.pageSize)));
  const at = $derived(Math.min(page, pages - 1));
  const visible = $derived(sorted.slice(at * prefs.pageSize, (at + 1) * prefs.pageSize));
  const current = $derived(sets.find((s) => s.name === setName));
  const modified = $derived(current !== undefined && JSON.stringify(current.filter) !== JSON.stringify(filter));

  const width = (c: Column<T>) => prefs.widths[c.id] ?? c.width ?? DEFAULT_WIDTH;
  const lead = $derived(selected ? SELECT_WIDTH : 0);
  const total = $derived(shown.reduce((n, c) => n + width(c), lead));
  /** left edge of a column that stays in view, or undefined */
  const stick = (i: number) => (i < prefs.stickyFirst ? `${shown.slice(0, i).reduce((n, c) => n + width(c), lead)}px` : undefined);

  const header = $derived(columns.find((c) => c.rowHeader) ?? columns[0]);
  const visibleKeys = $derived(selected ? visible.map(key) : []);
  const chosen = $derived(new Set(selected));
  const chosenHere = $derived(visibleKeys.filter((k) => chosen.has(k)).length);
  /** Selects or deselects rows; the others stay as they are. */
  function select(keys: string[], on: boolean) {
    const rest = (selected ?? []).filter((k) => !keys.includes(k));
    onselect?.(on ? [...rest, ...keys] : rest);
  }

  function setFilter(f: Filter) {
    filter = f;
    page = 0;
  }

  function setColumn(id: string, f: ColumnFilter | null) {
    const { [id]: _, ...rest } = filter.columns;
    setFilter({ ...filter, columns: f && (f.values ? f.values.length > 0 : f.text) ? { ...rest, [id]: f } : rest });
  }

  function toggleSort(c: Column<T>) {
    sort = { column: c.id, descending: sort?.column === c.id && !sort.descending };
    page = 0;
  }

  /** A cut text is shown in full as a tooltip. */
  function tip(e: PointerEvent) {
    const cell = (e.target as Element).closest<HTMLElement>('.cell');
    if (!cell) return;
    if (cell.scrollWidth > cell.clientWidth) cell.title = cell.innerText.trim();
    else cell.removeAttribute('title');
  }

  const ariaSort = (c: Column<T>) => (sort?.column === c.id ? (sort.descending ? 'descending' : 'ascending') : 'none');

  const savePrefs = () => writeStore(prefsKey, prefs);
  const setWidth = (c: Column<T>, w: number) => (prefs.widths[c.id] = Math.max(MIN_WIDTH, Math.round(w)));

  function startResize(e: PointerEvent, c: Column<T>) {
    const handle = e.currentTarget as HTMLElement;
    const x = e.clientX;
    const w = width(c);
    e.preventDefault();
    handle.setPointerCapture(e.pointerId);
    const move = (m: PointerEvent) => setWidth(c, w + m.clientX - x);
    handle.addEventListener('pointermove', move);
    handle.addEventListener('lostpointercapture', () => {
      handle.removeEventListener('pointermove', move);
      savePrefs();
    }, { once: true });
  }

  function keyResize(e: KeyboardEvent, c: Column<T>) {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    e.preventDefault();
    setWidth(c, width(c) + (e.key === 'ArrowRight' ? 10 : -10));
    savePrefs();
  }

  const describe = (c: Column<T>, f: ColumnFilter) =>
    `${c.header} ${f.not ? '≠' : f.values ? '=' : ':'} ${f.values ? f.values.map((v) => v || '-').join(', ') : f.text}`;

  function storeSets(list: { name: string; filter: Filter }[]) {
    sets = list;
    writeStore(setsKey, list);
  }

  function onSet(id: string) {
    if (id === '+save') {
      newName = '';
      dialog = 'save';
    } else if (id === '+update') {
      storeSets(sets.map((s) => (s.name === setName ? { name: s.name, filter: $state.snapshot(filter) } : s)));
    } else if (id === '+delete') {
      dialog = 'delete';
    } else {
      const s = sets.find((x) => `=${x.name}` === id);
      if (s) {
        setName = s.name;
        setFilter($state.snapshot(s.filter));
      }
    }
  }

  function clear() {
    setName = null;
    setFilter(emptyFilter());
  }

  function move(i: number, by: number) {
    if (!draft) return;
    const list = draft.contentDisplay;
    [list[i], list[i + by]] = [list[i + by], list[i]];
  }
</script>

<section class="table-view">
  <div class="bar">
    {@render toolbar?.()}
    <div class="row">
      <span class="search"><Icon name="search" /><input type="search" aria-label={labels.keyword} placeholder={labels.keyword} value={filter.q} oninput={(e) => setFilter({ ...filter, q: e.currentTarget.value })} /></span>
      <Menu
        items={[
          ...(sets.length > 0 ? sets.map((s) => ({ id: `=${s.name}`, text: s.name, checked: s.name === setName })) : [{ id: '+none', text: labels.noSavedFilters, disabled: true }]),
          { id: '+save', text: labels.saveFilter, disabled: !isFiltered(filter), separated: true },
          { id: '+update', text: labels.updateFilter, disabled: !modified },
          { id: '+delete', text: labels.deleteFilter, disabled: !current },
        ]}
        onselect={onSet}>
        {#snippet trigger()}{current ? `${current.name}${modified ? ' *' : ''}` : labels.savedFilters}<Icon name="down" />{/snippet}
      </Menu>
      <span class="end row">
        <Pagination page={at} pageSize={prefs.pageSize} total={sorted.length} onchange={(p) => (page = p)} />
        <button type="button" class="ghost icon" aria-label={labels.preferences} title={labels.preferences}
          onclick={() => { draft = $state.snapshot(prefs); dialog = 'prefs'; }}><Icon name="settings" /></button>
      </span>
    </div>
    {#if isFiltered(filter)}
      <div class="row">
        {#each Object.entries(filter.columns) as [id, f] (id)}
          {@const c = byId.get(id)}
          {#if c}
            <span class="chip"><span>{describe(c, f)}</span><button type="button" class="ghost" aria-label="{labels.clear}: {c.header}" onclick={() => setColumn(id, null)}><Icon name="close" /></button></span>
          {/if}
        {/each}
        <span class="muted">{filtered.length} / {rows.length}</span>
        <button type="button" class="ghost" onclick={clear}>{labels.clearFilter}</button>
      </div>
    {/if}
  </div>

  <div class="scroll" class:busy={loading && rows.length > 0}>
    <table style:width="{total}px" class:striped={prefs.stripedRows}>
      <colgroup>
        {#if selected}<col style:width="{SELECT_WIDTH}px" />{/if}
        {#each shown as c (c.id)}<col style:width="{width(c)}px" />{/each}
        <col />
      </colgroup>
      <thead>
        <tr>
          {#if selected}
            <td class:stick={prefs.stickyFirst > 0} style:left="0"><label class="pick"><input type="checkbox" aria-label={labels.selectAll} disabled={visible.length === 0}
              checked={chosenHere > 0 && chosenHere === visible.length} indeterminate={chosenHere > 0 && chosenHere < visible.length} onchange={(e) => select(visibleKeys, e.currentTarget.checked)} /></label></td>
          {/if}
          {#each shown as c, i (c.id)}
            {@const own = filter.columns[c.id]}
            <th scope="col" aria-sort={ariaSort(c)} class:stick={i < prefs.stickyFirst} style:left={stick(i)}>
              <div class="head">
                {#if c.sort === false}<span class="sort title">{c.header}</span>{:else}
                  <button type="button" class="ghost sort" onclick={() => toggleSort(c)}>
                    <span class="title">{c.header}</span>{#if sort?.column === c.id}<Icon name={sort.descending ? 'down' : 'up'} />{/if}
                  </button>
                {/if}
                {#if filterText(c)}
                  <Popover label={fill(labels.filterColumn, { name: c.header })} buttonClass={own ? 'ghost icon funnel on' : 'ghost icon funnel'} align="end"
                    onopen={(p) => p.querySelector('input')?.focus()}>
                    {#snippet trigger()}<Icon name="filter" />{/snippet}
                    {#snippet children(close)}
                      <form class="filter" onsubmit={(e) => { e.preventDefault(); close(); }}>
                        {#if c.enumerated}
                          <div class="values">
                            {#each choices(rows, c) as v (v.value)}
                              <label class="check">
                                <input type="checkbox" checked={own?.values?.includes(v.value) ?? false}
                                  onchange={(e) => setColumn(c.id, { ...own, values: e.currentTarget.checked ? [...(own?.values ?? []), v.value] : (own?.values ?? []).filter((x) => x !== v.value) })} />
                                {v.value || '-'} <span class="muted">{v.count}</span>
                              </label>
                            {:else}<span class="muted">{labels.noMatch}</span>{/each}
                          </div>
                        {:else}
                          <input type="search" aria-label={labels.contains} placeholder={labels.contains} value={own?.text ?? ''} oninput={(e) => setColumn(c.id, { ...own, text: e.currentTarget.value })} />
                        {/if}
                        <label class="check"><input type="checkbox" disabled={!own} checked={own?.not ?? false} onchange={(e) => setColumn(c.id, { ...own, not: e.currentTarget.checked || undefined })} />{labels.exclude}</label>
                      </form>
                    {/snippet}
                  </Popover>
                {/if}
              </div>
              <!-- a separator that can be moved is a widget (WAI-ARIA window splitter) -->
              <!-- svelte-ignore a11y_no_noninteractive_tabindex, a11y_no_noninteractive_element_interactions -->
              <span class="resizer" role="separator" aria-orientation="vertical" aria-label={fill(labels.resize, { name: c.header })} aria-valuenow={width(c)} tabindex="0"
                onpointerdown={(e) => startResize(e, c)} onkeydown={(e) => keyResize(e, c)}></span>
            </th>
          {/each}
          <td class="filler"></td>
        </tr>
      </thead>
      <tbody onpointerover={tip}>
        {#each visible as row (key(row))}
          {@const k = key(row)}
          <tr class:chosen={chosen.has(k)}>
            {#if selected}
              <td class="cell nopad" class:stick={prefs.stickyFirst > 0} style:left="0"><label class="pick"><input type="checkbox" aria-label="{labels.selectRow}: {header.text(row)}" checked={chosen.has(k)} onchange={(e) => select([k], e.currentTarget.checked)} /></label></td>
            {/if}
            {#each shown as c, i (c.id)}
              <svelte:element this={c.rowHeader ? 'th' : 'td'} scope={c.rowHeader ? 'row' : undefined} class={['cell', i < prefs.stickyFirst && 'stick', (c.wrap || prefs.wrapLines) && 'wrap']} style:left={stick(i)}>
                {#if c.cell}{@render c.cell(row)}{:else}{c.text(row)}{/if}
              </svelte:element>
            {/each}
            <td class="filler"></td>
          </tr>
        {/each}
      </tbody>
    </table>
    {#if visible.length === 0}
      <div class="empty muted">
        {#if loading}<Spinner />{:else if rows.length > 0}{labels.noMatch}{:else}{empty}{/if}
      </div>
    {/if}
  </div>
</section>

{#if dialog === 'prefs' && draft}
  <Modal title={labels.preferences} onclose={() => (dialog = null)} onconfirm={() => { prefs = draft!; savePrefs(); page = 0; dialog = null; }}>
    <label class="field"><span>{labels.pageSize}</span>
      <select bind:value={draft.pageSize}>{#each [20, 50, 100, 200] as n (n)}<option value={n}>{fill(labels.rows, { n })}</option>{/each}</select>
    </label>
    <label class="field"><span>{labels.stickyFirst}</span>
      <select bind:value={draft.stickyFirst}>{#each [0, 1, 2] as n (n)}<option value={n}>{n}</option>{/each}</select>
    </label>
    <div class="row">
      <label class="check"><input type="checkbox" bind:checked={draft.wrapLines} />{labels.wrapLines}</label>
      <label class="check"><input type="checkbox" bind:checked={draft.stripedRows} />{labels.stripedRows}</label>
    </div>
    <div class="field" role="group" aria-label={labels.columns}>
      <span>{labels.columns}</span>
      <ul>
        {#each draft.contentDisplay as d, i (d.id)}
          {@const c = byId.get(d.id)}
          {#if c}
            <li>
              <label class="check"><input type="checkbox" disabled={c.rowHeader} checked={d.visible || c.rowHeader} onchange={(e) => (d.visible = e.currentTarget.checked)} />{c.header}</label>
              <span>
                <button type="button" class="ghost icon" aria-label={fill(labels.moveUp, { name: c.header })} disabled={i === 0} onclick={() => move(i, -1)}><Icon name="up" /></button>
                <button type="button" class="ghost icon" aria-label={fill(labels.moveDown, { name: c.header })} disabled={i === draft.contentDisplay.length - 1} onclick={() => move(i, 1)}><Icon name="down" /></button>
              </span>
            </li>
          {/if}
        {/each}
      </ul>
    </div>
  </Modal>
{:else if dialog === 'save'}
  <Modal title={labels.saveFilter} canConfirm={newName.trim() !== ''} onclose={() => (dialog = null)}
    onconfirm={() => {
      const name = newName.trim();
      storeSets([...sets.filter((s) => s.name !== name), { name, filter: $state.snapshot(filter) }]);
      setName = name;
      dialog = null;
    }}>
    <label class="field"><span>{labels.filterName}</span><input type="text" maxlength="100" bind:value={newName} /><span class="muted small">{labels.filterHelp}</span></label>
  </Modal>
{:else if dialog === 'delete' && current}
  <Modal title={labels.deleteFilter} confirmLabel={labels.delete} danger onclose={() => (dialog = null)}
    onconfirm={() => { storeSets(sets.filter((s) => s.name !== setName)); setName = null; dialog = null; }}>
    <p>{fill(labels.deleteFilterConfirm, { name: current.name })}</p>
  </Modal>
{/if}

<style>
  .table-view {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 320px;
    min-width: 0;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: var(--radius);
    box-shadow: var(--shadow);
  }
  .bar {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 10px 12px;
  }
  .search {
    position: relative;
    flex: 0 1 260px;
    color: var(--fg-3);
  }
  .search :global(svg) {
    position: absolute;
    left: 8px;
    top: 50%;
    translate: 0 -50%;
    pointer-events: none;
  }
  .search input {
    width: 100%;
    padding-left: 30px;
  }
  .end {
    margin-left: auto;
    flex-wrap: nowrap;
  }
  .scroll {
    flex: 1;
    min-height: 0;
    overflow: auto;
    border-top: 1px solid var(--border);
    border-radius: 0 0 var(--radius) var(--radius);
  }
  .busy {
    opacity: 0.6;
  }
  table {
    min-width: 100%;
    table-layout: fixed;
    border-collapse: separate;
    border-spacing: 0;
  }
  thead th,
  thead td {
    position: sticky;
    top: 0;
    z-index: 2;
    padding: 0;
    background: var(--surface-2);
    border-bottom: 1px solid var(--border);
  }
  thead .stick {
    z-index: 3;
  }
  .head {
    display: flex;
    align-items: center;
    padding: 0 8px 0 0;
  }
  .sort {
    flex: 1;
    min-width: 0;
    gap: 2px;
    padding: var(--pad) 0 var(--pad) 10px;
    font-size: var(--fs-s);
    font-weight: 600;
    color: var(--fg-2);
  }
  .title {
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .head :global(.funnel) {
    padding: 3px;
    color: var(--fg-3);
    opacity: 0.55;
  }
  .head :global(.funnel:is(:hover, :focus-visible, [aria-expanded='true'])) {
    opacity: 1;
  }
  .head :global(.funnel.on) {
    color: var(--accent);
    opacity: 1;
  }
  .resizer {
    position: absolute;
    top: 0;
    right: 0;
    width: 9px;
    height: 100%;
    cursor: col-resize;
    touch-action: none;
  }
  .resizer::after {
    content: '';
    position: absolute;
    inset: 25% 0 25% auto;
    width: 1px;
    background: var(--border-strong);
  }
  .resizer:hover::after {
    inset: 0 0 0 auto;
    width: 2px;
    background: var(--accent);
  }
  .filter {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 4px;
    min-width: 180px;
  }
  .values {
    display: flex;
    flex-direction: column;
    gap: 4px;
    max-height: 260px;
    overflow: auto;
    padding: 2px;
  }

  .cell :global(a:not(:hover)) {
    text-decoration: none;
  }
  .cell {
    padding: var(--pad) 10px;
    text-align: start;
    font-weight: normal;
    vertical-align: top;
    background: var(--surface);
    border-bottom: 1px solid var(--border);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .cell.wrap {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
  }
  .nopad {
    padding: 0;
  }
  /* the whole cell is the target */
  .pick {
    display: flex;
    padding: calc(var(--pad) + 3px) 10px;
    cursor: pointer;
  }
  .filler {
    border-bottom: 1px solid var(--border);
  }
  .striped tbody tr:nth-child(even) > :is(.cell, .filler) {
    background: color-mix(in srgb, var(--surface-2) 55%, var(--surface));
  }
  tbody tr:hover > :is(.cell, .filler) {
    background: var(--surface-2);
  }
  tbody tr.chosen > :is(.cell, .filler) {
    background: var(--accent-bg);
  }
  .stick {
    position: sticky;
    z-index: 1;
  }
  .empty {
    padding: 32px 16px;
    text-align: center;
  }

  ul {
    list-style: none;
    width: 100%;
    margin: 0;
    padding: 0;
    border: 1px solid var(--border);
    border-radius: 6px;
  }
  li {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 2px 4px 2px 10px;
  }
  li + li {
    border-top: 1px solid var(--border);
  }
  p {
    margin: 0;
  }
</style>
