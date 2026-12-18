import { errorText } from '../../lib/api';
import { hasRole } from '../../lib/boot';
import { loadServers, type ServerRef } from '../../lib/zabbix';
import { flash } from './flash.svelte.ts';

const state = $state<{ list: ServerRef[]; loading: boolean }>({ list: [], loading: true });
let started = false;

/** Accessible Zabbix servers, read once per page. */
export function useServers(): { readonly list: ServerRef[]; readonly loading: boolean } {
  if (!started) {
    started = true;
    loadServers()
      .then((list) => (state.list = list))
      .catch((e) => flash('bad', errorText(e)))
      .finally(() => (state.loading = false));
  }
  return state;
}

/** Servers whose hosts and items the user may change. */
export const writableServers = (list: ServerRef[]): ServerRef[] => list.filter((s) => s.writable && (s.admin || hasRole('OPERATOR')));
