import { useEffect, useRef, useState } from 'react';
import Multiselect from '@cloudscape-design/components/multiselect';
import Select from '@cloudscape-design/components/select';

import { errorText } from '../lib/api';
import { t } from '../lib/boot';

/**
 * Selects whose choices can be many (hosts, host groups, users, ...): the choices are searched on the
 * server as the user types, never read in full. Nothing is read until the list is opened; then the
 * first {@link SEARCH_LIMIT} matches are shown, with a note to narrow the search when there are more.
 */

export interface Choice {
  value: string;
  label: string;
  description?: string;
}

export const SEARCH_LIMIT = 50;

/** Searches choices whose name contains {@code text} (empty: the first ones by name). */
export type ChoiceSearch = (text: string, limit: number) => Promise<Choice[]>;
/** Names of chosen values (e.g. when an existing record is edited). Missing values are left out. */
export type ChoiceResolve = (values: string[]) => Promise<Choice[]>;

function useRemoteChoices(search: ChoiceSearch, deps: unknown[]) {
  const [options, setOptions] = useState<Choice[]>([]);
  const [status, setStatus] = useState<'pending' | 'loading' | 'finished' | 'error'>('pending');
  const [error, setError] = useState<string | undefined>();
  const [more, setMore] = useState(false);
  const seq = useRef(0);
  const timer = useRef<number | undefined>(undefined);

  // another server or kind: the previous results do not apply
  useEffect(() => {
    seq.current++;
    setOptions([]);
    setStatus('pending');
  }, deps);

  const load = (text: string) => {
    window.clearTimeout(timer.current);
    const n = ++seq.current;
    setStatus('loading');
    timer.current = window.setTimeout(async () => {
      try {
        const r = await search(text.trim(), SEARCH_LIMIT);
        if (n !== seq.current) return;
        setOptions(r);
        setMore(r.length >= SEARCH_LIMIT);
        setStatus('finished');
      } catch (e) {
        if (n !== seq.current) return;
        setError(errorText(e));
        setStatus('error');
      }
    }, text.trim() ? 300 : 0);
  };
  return { options, status, error, more, load };
}

/** Labels of values, from search results, choices made and {@code resolve}. */
function useLabels(values: string[], resolve: ChoiceResolve | undefined, deps: unknown[]) {
  const [labels, setLabels] = useState<Record<string, string>>({});
  const asked = useRef(new Set<string>());
  useEffect(() => {
    asked.current = new Set();
    setLabels({});
  }, deps);
  useEffect(() => {
    if (!resolve) return;
    const missing = values.filter((v) => v !== '' && labels[v] === undefined && !asked.current.has(v));
    if (missing.length === 0) return;
    missing.forEach((v) => asked.current.add(v));
    resolve(missing)
      .then((r) => setLabels((l) => ({ ...l, ...Object.fromEntries(r.map((c) => [c.value, c.label])) })))
      .catch(() => undefined);
  }, [values.join(','), ...deps]);
  const remember = (choices: readonly { value?: string; label?: string }[]) =>
    setLabels((l) => ({ ...l, ...Object.fromEntries(choices.filter((c) => c.value).map((c) => [c.value!, c.label ?? c.value!])) }));
  return { labels, remember };
}

interface CommonProps {
  search: ChoiceSearch;
  resolve?: ChoiceResolve;
  /** what the choices depend on (server, kind): changing it clears the results */
  deps?: unknown[];
  placeholder?: string;
  disabled?: boolean;
  invalid?: boolean;
}

function statusProps(c: ReturnType<typeof useRemoteChoices>) {
  return {
    statusType: c.status,
    loadingText: t('select.loading'),
    errorText: c.error ?? t('error.internal'),
    finishedText: c.more ? t('select.more', { n: SEARCH_LIMIT }) : undefined,
    empty: t('select.noMatch'),
    filteringType: 'manual' as const,
    filteringPlaceholder: t('select.searchPlaceholder'),
    onLoadItems: (e: { detail: { filteringText: string } }) => c.load(e.detail.filteringText),
  };
}

export function RemoteSelect({ value, onChange, search, resolve, deps = [], fixed = [], placeholder, disabled, invalid }: CommonProps & {
  value: string | null;
  onChange: (choice: Choice) => void;
  /** choices always offered first, e.g. "all groups" with value "" */
  fixed?: Choice[];
}) {
  const c = useRemoteChoices(search, deps);
  const { labels, remember } = useLabels(value ? [value] : [], resolve, deps);
  const fixedChoice = fixed.find((f) => f.value === value);
  const selected = value === null ? null : fixedChoice ?? { value, label: labels[value] ?? value };
  return (
    <Select
      {...statusProps(c)}
      options={[...fixed, ...c.options.filter((o) => !fixed.some((f) => f.value === o.value))]}
      selectedOption={selected}
      onChange={(e) => {
        const o = e.detail.selectedOption;
        remember([o]);
        onChange({ value: o.value ?? '', label: o.label ?? o.value ?? '' });
      }}
      placeholder={placeholder ?? t('select.searchToChoose')}
      disabled={disabled}
      invalid={invalid}
    />
  );
}

export function RemoteMultiselect({ values, onChange, search, resolve, deps = [], placeholder, disabled, invalid, hideTokens }: CommonProps & {
  values: string[];
  /** the chosen values with their names */
  onChange: (choices: Choice[]) => void;
  hideTokens?: boolean;
}) {
  const c = useRemoteChoices(search, deps);
  const { labels, remember } = useLabels(values, resolve, deps);
  return (
    <Multiselect
      {...statusProps(c)}
      options={c.options}
      selectedOptions={values.map((v) => ({ value: v, label: labels[v] ?? v }))}
      onChange={(e) => {
        const chosen = e.detail.selectedOptions.map((o) => ({ value: o.value ?? '', label: o.label ?? o.value ?? '' }));
        remember(chosen);
        onChange(chosen);
      }}
      placeholder={placeholder ?? t('select.searchToChoose')}
      disabled={disabled}
      invalid={invalid}
      hideTokens={hideTokens}
    />
  );
}
