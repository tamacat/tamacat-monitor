<script lang="ts">
  import { tick, type Snippet } from 'svelte';

  /**
   * A button that opens a panel next to it. Built on the Popover API: the browser closes it on Escape and
   * on clicks elsewhere, keeps one open at a time and returns the focus.
   */
  let {
    trigger,
    children,
    label,
    buttonClass = '',
    role = 'dialog',
    align = 'start',
    disabled = false,
    onopen,
  }: {
    trigger: Snippet;
    children: Snippet<[close: () => void]>;
    /** name of the button (when its content is no text) and of the panel */
    label?: string;
    buttonClass?: string;
    role?: 'dialog' | 'menu';
    align?: 'start' | 'end';
    disabled?: boolean;
    onopen?: (panel: HTMLElement) => void;
  } = $props();

  const id = $props.id();
  let button: HTMLButtonElement;
  let panel: HTMLDivElement;
  let open = $state(false);
  let placed = $state(false);

  const close = () => panel.hidePopover();

  /** Below the button (above it when there is more room), inside the window. */
  function place() {
    const b = button.getBoundingClientRect();
    const gap = 4;
    const below = window.innerHeight - b.bottom - gap * 2;
    const above = b.top - gap * 2;
    const up = panel.scrollHeight > below && above > below;
    panel.style.maxHeight = `${Math.max(120, up ? above : below)}px`;
    panel.style.minWidth = `${b.width}px`;
    const w = panel.offsetWidth;
    const left = align === 'end' ? b.right - w : b.left;
    panel.style.left = `${Math.max(8, Math.min(left, document.documentElement.clientWidth - w - 8))}px`;
    panel.style.top = `${up ? b.top - gap - panel.offsetHeight : b.bottom + gap}px`;
  }

  async function ontoggle(e: ToggleEvent) {
    open = e.newState === 'open';
    if (!open) return;
    await tick();
    place();
    placed = true;
    await tick();
    onopen?.(panel);
  }

  // follow the button: scrolling, a resized window or changed content can move it
  $effect(() => {
    if (!open) return;
    let last = '';
    let frame = requestAnimationFrame(function follow() {
      const b = button.getBoundingClientRect();
      const now = [b.left, b.top, b.width, b.height, panel.scrollWidth, panel.scrollHeight, window.innerWidth, window.innerHeight].join();
      if (now !== last) {
        last = now;
        place();
      }
      frame = requestAnimationFrame(follow);
    });
    return () => {
      placed = false;
      cancelAnimationFrame(frame);
    };
  });
</script>

<button bind:this={button} type="button" class={buttonClass} popovertarget={id} aria-haspopup={role} aria-expanded={open} aria-label={label} title={label} {disabled}>
  {@render trigger()}
</button>
<div bind:this={panel} {id} popover="auto" class="panel" class:placed {role} aria-label={label} {ontoggle}>
  {#if open}{@render children(close)}{/if}
</div>

<style>
  .panel {
    position: fixed;
    inset: auto;
    margin: 0;
    padding: 6px;
    overflow: auto;
    max-width: calc(100vw - 16px);
    border: 1px solid var(--border-strong);
    border-radius: var(--radius);
    background: var(--surface);
    color: var(--fg);
    box-shadow: var(--shadow-pop);
    font-weight: normal;
    text-align: start;
    white-space: normal;
    visibility: hidden;
  }
  .panel.placed {
    visibility: visible;
  }
</style>
