<script lang="ts">
  import type { Snippet } from 'svelte';

  /** A named form control. {@code group}: the content is no single native control (it names itself). */
  let { label, help, error, group = false, children }: { label: string; help?: string; error?: string; group?: boolean; children: Snippet } = $props();
</script>

<svelte:element this={group ? 'div' : 'label'} class="field" role={group ? 'group' : undefined} aria-label={group ? label : undefined}>
  <span>{label}</span>
  {@render children()}
  {#if error}<span class="error small" role="alert">{error}</span>{/if}
  {#if help}<span class="muted small">{help}</span>{/if}
</svelte:element>

<style>
  .field {
    min-width: 0;
  }
  label.field > :global(:is(input, textarea, select)) {
    width: 100%;
  }
  .error {
    color: var(--bad);
  }
</style>
