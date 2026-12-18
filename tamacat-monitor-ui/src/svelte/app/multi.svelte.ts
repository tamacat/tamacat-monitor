import { api, errorText } from '../../lib/api';
import { failedServers, flatten, query, truncatedServers, type MultiResult, type WithServer } from '../../lib/zabbix';
import { flash } from './flash.svelte.ts';

/** Rows read from several Zabbix servers, with the servers that failed or reached the limit. */
export class MultiList<T> {
  rows = $state.raw<WithServer<T>[]>([]);
  failed = $state.raw<{ serverName: string; error: string }[]>([]);
  truncated = $state.raw<string[]>([]);
  loading = $state(false);
  /** rows have been asked for */
  searched = $state(false);

  constructor(private readonly path: string, readonly limit: number) {}

  /** {@code servers}: none means all. */
  async fetch(params: Parameters<typeof query>[0], servers: number[]): Promise<void> {
    this.loading = this.searched = true;
    try {
      const r = await api.get<MultiResult<T>>(this.path + query({ ...params, limit: this.limit }, servers));
      this.rows = flatten(r);
      this.failed = failedServers(r);
      this.truncated = truncatedServers(r, this.limit);
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      this.loading = false;
    }
  }

  clear(): void {
    this.rows = [];
    this.failed = [];
    this.truncated = [];
    this.searched = false;
  }
}
