<script lang="ts">
  import Icon from './Icon.svelte';
  import Popover from './Popover.svelte';
  import { fill, labels } from './labels.ts';
  import { amountText, samePeriod, toInstants, toLocalInput, type Period } from './range.ts';

  /** A period: one of the given relative ones, or two instants. */
  let { value, onchange, relative, validate, label, locale }: {
    value: Period;
    onchange: (p: Period) => void;
    relative: Extract<Period, { type: 'relative' }>[];
    /** why a period cannot be chosen, or null */
    validate: (p: Period) => string | null;
    label: string;
    locale: string;
  } = $props();

  const name = (p: Period) =>
    p.type === 'relative'
      ? fill(labels.last, { period: amountText(p.amount, p.unit, locale) })
      : new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeStyle: 'short' }).formatRange(new Date(p.from), new Date(p.to));

  let from = $state('');
  let to = $state('');
  const custom = $derived.by((): Period | null => {
    const [f, t] = [new Date(from), new Date(to)];
    return isNaN(+f) || isNaN(+t) ? null : { type: 'absolute', from: f.toISOString(), to: t.toISOString() };
  });
  const problem = $derived(custom && validate(custom));

  function opened(panel: HTMLElement) {
    [from, to] = toInstants(value).map(toLocalInput);
    (panel.querySelector<HTMLElement>('[aria-pressed="true"]') ?? panel.querySelector('button'))?.focus();
  }

  function choose(p: Period, close: () => void) {
    close();
    onchange(p);
  }
</script>

<Popover label={`${label}: ${name(value)}`} onopen={opened}>
  {#snippet trigger()}<Icon name="calendar" />{name(value)}<Icon name="down" />{/snippet}
  {#snippet children(close)}
    <div class="presets">
      {#each relative as p (name(p))}
        <button type="button" class="ghost" aria-pressed={samePeriod(p, value)} disabled={validate(p) !== null} onclick={() => choose(p, close)}>
          <span class="mark">{#if samePeriod(p, value)}<Icon name="check" />{/if}</span>{name(p)}
        </button>
      {/each}
    </div>
    <form onsubmit={(e) => { e.preventDefault(); if (custom && !problem) choose(custom, close); }}>
      <h3>{labels.customPeriod}</h3>
      <label class="field"><span>{labels.from}</span><input type="datetime-local" required bind:value={from} /></label>
      <label class="field"><span>{labels.to}</span><input type="datetime-local" required bind:value={to} /></label>
      {#if problem}<p role="alert">{problem}</p>{/if}
      <button type="submit" class="primary" disabled={!custom || problem !== null}>{labels.apply}</button>
    </form>
  {/snippet}
</Popover>

<style>
  .presets {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }
  .presets button {
    padding: var(--pad) 12px var(--pad) 4px;
  }
  .mark {
    flex: none;
    width: 16px;
    height: 16px;
  }
  form {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
    margin-top: 6px;
    padding: 10px 6px 6px;
    border-top: 1px solid var(--border);
  }
  p {
    margin: 0;
    max-width: 260px;
    color: var(--bad);
  }
</style>
