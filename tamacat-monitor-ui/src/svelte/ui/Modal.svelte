<script lang="ts">
  import type { Snippet } from 'svelte';
  import { labels } from './labels.ts';

  /** A dialog (created when shown; native <dialog>: focus stays inside and Escape cancels). */
  let { title, confirmLabel, danger = false, canConfirm = true, wide = false, locked = false, onconfirm, onclose, children, actions }: {
    title: string;
    confirmLabel?: string;
    danger?: boolean;
    canConfirm?: boolean;
    wide?: boolean;
    /** something runs that must not be left */
    locked?: boolean;
    /** the confirm button, and Enter in a field */
    onconfirm: () => void | Promise<void>;
    onclose: () => void;
    children: Snippet;
    /** buttons instead of the confirm button; one of them must submit the form */
    actions?: Snippet<[busy: boolean]>;
  } = $props();

  let confirming = $state(false);
  const busy = $derived(confirming || locked);

  async function submit(e: SubmitEvent) {
    e.preventDefault();
    if (busy || !canConfirm) return;
    confirming = true;
    try {
      await onconfirm();
    } finally {
      confirming = false;
    }
  }

  function show(dialog: HTMLDialogElement) {
    dialog.showModal();
  }
</script>

<dialog {@attach show} class:wide aria-label={title} oncancel={(e) => { if (e.target === e.currentTarget) { e.preventDefault(); if (!busy) onclose(); } }}>
  <form onsubmit={submit} novalidate>
    <h2>{title}</h2>
    <div class="content">{@render children()}</div>
    <div class="actions">
      <button type="button" disabled={busy} onclick={onclose}>{labels.cancel}</button>
      {#if actions}{@render actions(busy)}{:else}
        <button type="submit" class={danger ? 'danger' : 'primary'} disabled={busy || !canConfirm}>{confirmLabel ?? labels.save}</button>
      {/if}
    </div>
  </form>
</dialog>

<style>
  dialog {
    width: min(560px, calc(100vw - 32px));
    max-width: none;
    max-height: calc(100vh - 32px);
    padding: 0;
    border: 1px solid var(--border);
    border-radius: 10px;
    background: var(--surface);
    color: var(--fg);
    box-shadow: var(--shadow-pop);
  }
  dialog.wide {
    width: min(860px, calc(100vw - 32px));
  }
  dialog::backdrop {
    background: rgb(10 15 25 / 45%);
  }
  form {
    display: flex;
    flex-direction: column;
    gap: 14px;
    max-height: calc(100vh - 34px);
    padding: 18px 20px;
  }
  .content {
    display: flex;
    flex-direction: column;
    gap: 14px;
    overflow: auto;
    /* room for focus outlines, which the scrolling box would cut */
    margin: -3px;
    padding: 3px;
  }
  .actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }
</style>
