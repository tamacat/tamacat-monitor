<script lang="ts">
  import type { Snippet } from 'svelte';

  /** A titled block of a page. */
  let { title, count, help, actions, children }: { title: string; count?: number; help?: string; actions?: Snippet; children: Snippet } = $props();
</script>

<section class="card">
  <div class="row spread">
    <h2>{title}{#if count !== undefined}{' '}<span class="muted">{count}</span>{/if}</h2>
    {@render actions?.()}
  </div>
  {#if help}<p class="muted small">{help}</p>{/if}
  {@render children()}
</section>

<style>
  section {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 12px 16px;
  }
  p {
    margin: -6px 0 0;
  }
</style>
