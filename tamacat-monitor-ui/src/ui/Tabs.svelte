<script lang="ts">
  let { tabs, active, onchange }: {
    tabs: { id: string; label: string; disabled?: boolean; hint?: string }[];
    active: string;
    onchange: (id: string) => void;
  } = $props();

  function onkeydown(e: KeyboardEvent) {
    if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return;
    const list = [...(e.currentTarget as HTMLElement).querySelectorAll<HTMLElement>('button:not(:disabled)')];
    const i = list.indexOf(document.activeElement as HTMLElement) + (e.key === 'ArrowRight' ? 1 : -1);
    const next = list[(i + list.length) % list.length];
    next?.focus();
    next?.click();
  }
</script>

<div class="tabs" role="tablist" tabindex="-1" {onkeydown}>
  {#each tabs as tab (tab.id)}
    <button type="button" role="tab" class:active={active === tab.id} aria-selected={active === tab.id} tabindex={active === tab.id ? 0 : -1}
      disabled={tab.disabled} title={tab.disabled ? tab.hint : undefined} onclick={() => onchange(tab.id)}>{tab.label}</button>
  {/each}
</div>

<style>
  .tabs {
    display: flex;
    gap: 2px;
    border-bottom: 1px solid var(--border);
  }
  button {
    border: 0;
    border-bottom: 2px solid transparent;
    border-radius: 0;
    background: transparent;
    color: var(--fg-2);
    padding: 8px 14px;
    font-weight: 600;
  }
  button.active {
    color: var(--accent);
    border-bottom-color: var(--accent);
  }
</style>
