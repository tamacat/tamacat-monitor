import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';

/** Names of chosen ids (hosts, users, ...): read once for the ids given, then added as the user chooses. */
export class Names {
  private known = $state<Record<string, string>>({});

  constructor(resolve: (ids: string[]) => Promise<Choice[]>, ids: (string | number)[]) {
    const unique = [...new Set(ids.map(String))].filter((id) => id !== '');
    // without the name, the id is shown
    if (unique.length > 0) resolve(unique).then((l) => l.forEach((c) => this.add(c))).catch(() => undefined);
  }

  add(c: Choice): void {
    this.known[c.value] = c.label;
  }

  choice(id: string | number): Choice {
    return { value: String(id), label: this.known[id] ?? String(id) };
  }
}
