<script lang="ts">
  import Icon from './Icon.svelte';
  import { labels } from './labels.ts';

  /** Page is counted from 0. */
  let { page, pageSize, total, onchange }: { page: number; pageSize: number; total: number; onchange: (page: number) => void } = $props();
  const pages = $derived(Math.max(1, Math.ceil(total / pageSize)));
</script>

<nav>
  <span class="muted">{total === 0 ? 0 : page * pageSize + 1}–{Math.min(total, (page + 1) * pageSize)} / {total}</span>
  <button type="button" class="ghost icon" aria-label={labels.previousPage} disabled={page === 0} onclick={() => onchange(page - 1)}><Icon name="left" /></button>
  <button type="button" class="ghost icon" aria-label={labels.nextPage} disabled={page >= pages - 1} onclick={() => onchange(page + 1)}><Icon name="right" /></button>
</nav>

<style>
  nav {
    display: flex;
    align-items: center;
    font-variant-numeric: tabular-nums;
  }
  span {
    margin-right: 6px;
  }
</style>
