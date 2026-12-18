import { api, errorText } from '../../lib/api';
import { query } from '../../lib/zabbix';
import { flash } from './flash.svelte.ts';

type Params = Parameters<typeof query>[0];

/** Rows per request (the API maximum). */
const PAGE = 200;

/** Rows of one Zabbix server, read in pages until a short page or {@code limit} rows. */
export class PagedList<T> {
  rows = $state.raw<T[]>([]);
  loading = $state(false);
  /** when the rows were read */
  updated = $state('');
  /** server of the rows; null until the first search */
  server = $state<number | null>(null);
  readonly limit: number;
  private readonly path: string;
  private params: Params = {};
  private seq = 0;

  /** {@code path}: below the server, e.g. "items". */
  constructor(path: string, limit: number) {
    this.path = path;
    this.limit = limit;
  }

  async fetch(server: number, params: Params): Promise<void> {
    this.server = server;
    this.params = params;
    this.loading = true;
    await this.read(false);
  }

  /** Reads the rows again with the same conditions, unless the user waits for a search. */
  async refresh(): Promise<void> {
    if (this.server !== null && !this.loading) await this.read(true);
  }

  /** Back to the state before the first search. */
  clear(): void {
    this.seq++;
    this.rows = [];
    this.loading = false;
    this.updated = '';
    this.server = null;
  }

  private async read(quiet: boolean): Promise<void> {
    const n = ++this.seq;
    try {
      const all: T[] = [];
      for (let offset = 0; offset < this.limit; offset += PAGE) {
        const page = await api.get<T[]>(`/api/zabbix/servers/${this.server}/${this.path}` + query({ ...this.params, limit: PAGE, offset }));
        // another search was started, or the list was cleared
        if (n !== this.seq) return;
        all.push(...page);
        if (page.length < PAGE) break;
      }
      this.rows = all;
      this.updated = new Date().toISOString();
    } catch (e) {
      if (n !== this.seq) return;
      flash('bad', errorText(e));
      if (!quiet) this.rows = [];
    } finally {
      if (n === this.seq) this.loading = false;
    }
  }
}
