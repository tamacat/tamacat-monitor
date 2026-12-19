<script lang="ts" module>
  export interface MenuItem {
    id: string;
    text: string;
    disabled?: boolean;
    checked?: boolean;
    /** a line above the item */
    separated?: boolean;
  }
</script>

<script lang="ts">
  import type { Snippet } from 'svelte';
  import Icon from './Icon.svelte';
  import Popover from './Popover.svelte';

  /** A button with a list of commands. Arrow keys, Home and End move between them. */
  let { items, onselect, trigger, label, buttonClass = '', align = 'start' }: {
    items: MenuItem[];
    onselect: (id: string) => void;
    trigger: Snippet;
    label?: string;
    buttonClass?: string;
    align?: 'start' | 'end';
  } = $props();

  function onkeydown(e: KeyboardEvent) {
    const list = [...(e.currentTarget as HTMLElement).querySelectorAll<HTMLElement>('button:not(:disabled)')];
    const i = list.indexOf(document.activeElement as HTMLElement);
    const next = { ArrowDown: i + 1, ArrowUp: i - 1, Home: 0, End: list.length - 1 }[e.key];
    if (next === undefined || list.length === 0) return;
    e.preventDefault();
    list[(next + list.length) % list.length].focus();
  }
</script>

<Popover {trigger} {label} {buttonClass} {align} role="menu" onopen={(p) => p.querySelector<HTMLElement>('button:not(:disabled)')?.focus()}>
  {#snippet children(close)}
    <div class="items" role="none" {onkeydown}>
      {#each items as item (item.id)}
        {#if item.separated}<hr />{/if}
        <button
          type="button"
          class="ghost"
          role={item.checked === undefined ? 'menuitem' : 'menuitemradio'}
          aria-checked={item.checked}
          disabled={item.disabled}
          onclick={() => { close(); onselect(item.id); }}>
          <span class="mark">{#if item.checked}<Icon name="check" />{/if}</span>{item.text}
        </button>
      {/each}
    </div>
  {/snippet}
</Popover>

<style>
  .items {
    display: flex;
    flex-direction: column;
    min-width: 160px;
  }
  button {
    padding: var(--pad) 12px var(--pad) 4px;
    white-space: normal;
    text-align: start;
  }
  .mark {
    flex: none;
    width: 16px;
    height: 16px;
  }
  hr {
    width: 100%;
    margin: 4px 0;
    border: 0;
    border-top: 1px solid var(--border);
  }
</style>
