<script lang="ts" generics="T">
  import type { Snippet } from 'svelte';
  import type { Column } from './table.ts';

  /** A short table without filters, sorting and paging (DataTable has them). */
  let { rows, columns, empty }: { rows: readonly T[]; columns: Column<T>[]; empty: Snippet } = $props();
</script>

{#if rows.length === 0}
  <div class="muted">{@render empty()}</div>
{:else}
  <div class="scroll">
    <table>
      <thead><tr>{#each columns as c (c.id)}<th scope="col">{c.header}</th>{/each}</tr></thead>
      <tbody>
        {#each rows as row, i (i)}
          <tr>
            {#each columns as c (c.id)}
              <svelte:element this={c.rowHeader ? 'th' : 'td'} scope={c.rowHeader ? 'row' : undefined} class="cell" style:min-width={c.width ? `${c.width}px` : undefined}>{#if c.cell}{@render c.cell(row)}{:else}{c.text(row)}{/if}</svelte:element>
            {/each}
          </tr>
        {/each}
      </tbody>
    </table>
  </div>
{/if}

<style>
  .scroll {
    overflow-x: auto;
  }
  table {
    width: 100%;
    border-collapse: collapse;
  }
  th,
  .cell {
    padding: var(--pad) 12px var(--pad) 0;
    text-align: start;
    vertical-align: top;
    border-bottom: 1px solid var(--border);
  }
  .cell {
    min-width: 90px;
    font-weight: normal;
    overflow-wrap: anywhere;
  }
  .cell :global(a:not(:hover)) {
    text-decoration: none;
  }
  tbody tr:last-child .cell {
    border-bottom: 0;
  }
  thead th {
    font-size: var(--fs-s);
    font-weight: 600;
    white-space: nowrap;
    color: var(--fg-3);
  }
</style>
