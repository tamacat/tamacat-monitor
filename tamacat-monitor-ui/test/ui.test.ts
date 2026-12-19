import assert from 'node:assert/strict';
import { test } from 'node:test';

import { nearest, timeTicks, valueTicks } from '../src/svelte/ui/chart.ts';
import { amountText, toInstants, toLocalInput } from '../src/svelte/ui/range.ts';
import { applyFilter, applySort, choices, emptyFilter, mergePrefs, type Column } from '../src/svelte/ui/table.ts';

interface Row { name: string; status: string; n: number }
const columns: Column<Row>[] = [
  { id: 'name', header: 'Name', text: (r) => r.name, rowHeader: true },
  { id: 'status', header: 'Status', text: (r) => r.status, enumerated: true },
  { id: 'n', header: 'N', text: (r) => String(r.n), filter: false, sort: (r) => r.n },
];
const rows: Row[] = [
  { name: 'web-10', status: 'up', n: 5 },
  { name: 'web-2', status: 'down', n: 30 },
  { name: 'db-1', status: 'up', n: 200 },
];
const names = (r: readonly Row[]) => r.map((x) => x.name);

test('keyword: all words, any column, not the unfiltered ones', () => {
  assert.deepEqual(names(applyFilter(rows, columns, { q: 'WEB up', columns: {} })), ['web-10']);
  assert.deepEqual(names(applyFilter(rows, columns, { q: '200', columns: {} })), []);
  assert.equal(applyFilter(rows, columns, emptyFilter()), rows);
});

test('column filters: values, text and exclusion combine', () => {
  assert.deepEqual(names(applyFilter(rows, columns, { q: '', columns: { status: { values: ['up'] } } })), ['web-10', 'db-1']);
  assert.deepEqual(names(applyFilter(rows, columns, { q: '', columns: { status: { values: ['up'] }, name: { text: 'web', not: true } } })), ['db-1']);
  // a stored filter for a column that no longer exists is ignored
  assert.equal(applyFilter(rows, columns, { q: '', columns: { gone: { text: 'x' } } }).length, 3);
});

test('choices count the rows per value', () => {
  assert.deepEqual(choices(rows, columns[1]), [{ value: 'down', count: 1 }, { value: 'up', count: 2 }]);
});

test('sort: natural order of names, numbers by value', () => {
  assert.deepEqual(names(applySort(rows, columns, { column: 'name', descending: false })), ['db-1', 'web-2', 'web-10']);
  assert.deepEqual(names(applySort(rows, columns, { column: 'n', descending: true })), ['db-1', 'web-2', 'web-10']);
});

test('preferences: new columns are added, removed ones dropped', () => {
  const p = mergePrefs({ pageSize: 20, contentDisplay: [{ id: 'gone', visible: true }, { id: 'n', visible: false }] }, columns);
  assert.equal(p.pageSize, 20);
  assert.deepEqual(p.contentDisplay, [{ id: 'n', visible: false }, { id: 'name', visible: true }, { id: 'status', visible: true }]);
});

test('value ticks are round and cover the data', () => {
  assert.deepEqual(valueTicks(0, 100, 5), [0, 20, 40, 60, 80, 100]);
  const b = valueTicks(0, 3 * 1024 ** 3, 3, 1024);
  assert.deepEqual(b.map((x) => x / 1024 ** 3), [0, 1, 2, 3]);
  for (const [lo, hi] of [[5, 5], [0, 0], [-3, 7], [1e9, 1.0001e9], [0.00001, 0.00002]]) {
    const t = valueTicks(lo, hi, 5);
    assert.ok(t[0] <= lo && t.at(-1)! >= hi && t.length >= 2 && t.length <= 8, `${lo}..${hi}: ${t}`);
  }
});

test('time ticks are at round local times inside the period', () => {
  const at = (...a: [number, number, number?, number?, number?]) => new Date(...a).getTime();
  const hour = timeTicks(at(2026, 11, 19, 10, 7), at(2026, 11, 19, 11, 7), 6);
  assert.equal(hour.ticks[0], at(2026, 11, 19, 10, 10));
  assert.equal(hour.ticks.length, 6);
  const month = timeTicks(at(2026, 11, 1), at(2026, 11, 31), 8);
  assert.equal(month.unit, 'day');
  const years = timeTicks(at(2024, 5, 10), at(2026, 5, 10), 8);
  assert.ok(years.ticks.every((t) => new Date(t).getDate() === 1) && years.ticks.length >= 3);
});

test('nearest point', () => {
  const p = [{ x: 0 }, { x: 10 }, { x: 20 }];
  assert.deepEqual([-5, 4, 5, 6, 99].map((x) => nearest(p, x)), [0, 0, 0, 1, 2]);
  assert.equal(nearest([], 1), -1);
});

test('periods', () => {
  assert.deepEqual(toInstants({ type: 'relative', amount: 3, unit: 'hour' }, 1e10), [1e10 - 3 * 3.6e6, 1e10]);
  assert.equal(amountText(3, 'hour', 'en-US'), '3 hours');
  assert.equal(amountText(3, 'hour', 'ja-JP').replace(/\s/g, ''), '3時間');
  assert.equal(toLocalInput(new Date(2026, 0, 2, 3, 4).getTime()), '2026-01-02T03:04');
});
