/**
 * Texts of the shared components. They know nothing about the application's messages: it passes its own
 * with {@link setLabels} before the first component is created. "{n}" / "{name}" are replaced.
 */
export const labels = {
  close: 'Close',
  cancel: 'Cancel',
  save: 'Save',
  delete: 'Delete',
  loading: 'Loading',
  clear: 'Clear',
  searchPlaceholder: 'Search by name',
  searching: 'Searching...',
  noMatch: 'No matches',
  moreChoices: 'Only the first {n} are shown. Type more of the name to narrow them down.',
  error: 'Failed to load.',
  // table
  keyword: 'Filter the rows',
  filterColumn: 'Filter {name}',
  contains: 'Contains',
  exclude: 'Exclude',
  clearFilter: 'Clear filter',
  savedFilters: 'Saved filters',
  noSavedFilters: 'No saved filters',
  saveFilter: 'Save as new filter',
  updateFilter: 'Update the current filter',
  deleteFilter: 'Delete the filter',
  deleteFilterConfirm: 'Delete the filter "{name}"?',
  filterName: 'Filter name',
  filterHelp: 'Kept in this browser for this list.',
  preferences: 'Preferences',
  pageSize: 'Page size',
  rows: '{n} rows',
  wrapLines: 'Wrap lines',
  stripedRows: 'Striped rows',
  selectAll: 'Select all',
  selectRow: 'Select row',
  stickyFirst: 'Stick first columns',
  columns: 'Columns',
  moveUp: 'Move {name} up',
  moveDown: 'Move {name} down',
  resize: 'Width of {name}',
  previousPage: 'Previous page',
  nextPage: 'Next page',
  // period
  last: 'Last {period}',
  customPeriod: 'Custom period',
  from: 'From',
  to: 'To',
  apply: 'Apply',
  // chart
  chartHelp: 'Arrow keys read the values. Drag to zoom into a period.',
};

export type Labels = typeof labels;

export function setLabels(l: Partial<Labels>): void {
  Object.assign(labels, l);
}

/** A label with its placeholders replaced. */
export function fill(text: string, params: Record<string, string | number>): string {
  return text.replace(/\{(\w+)\}/g, (all, k: string) => (k in params ? String(params[k]) : all));
}
