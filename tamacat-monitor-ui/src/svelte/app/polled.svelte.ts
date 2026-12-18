import { api, errorText } from '../../lib/api';

const INTERVAL = 60_000;

/**
 * An answer read when the page is shown, then every minute while {@code auto} is set. After a failure the
 * last answer stays, with the error. Create it while a component is initialized.
 */
export class Polled<T> {
  data = $state.raw<T | null>(null);
  error = $state('');
  loading = $state(false);
  auto = $state(true);
  private readonly path: string;

  constructor(path: string) {
    this.path = path;
    void this.load();
    $effect(() => {
      if (!this.auto) return;
      const id = setInterval(() => void this.load(), INTERVAL);
      return () => clearInterval(id);
    });
  }

  async load(): Promise<void> {
    if (this.loading) return;
    this.loading = true;
    try {
      this.data = await api.get<T>(this.path);
      this.error = '';
    } catch (e) {
      this.error = errorText(e);
    } finally {
      this.loading = false;
    }
  }
}
