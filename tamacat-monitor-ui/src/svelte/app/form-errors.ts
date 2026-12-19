import { errorText, fieldError } from '../../lib/api';

export interface FormErrors<K extends string> {
  /** messages to show at the fields */
  fields: Partial<Record<K, string>>;
  /** message of an error that belongs to none of the fields */
  general: string;
}

/** Splits an error of the API over the fields of a form; {@code null}: no error. */
export function formErrors<K extends string>(e: unknown, names: readonly K[]): FormErrors<K> {
  const fields: Partial<Record<K, string>> = {};
  for (const k of names) {
    const text = fieldError(e, k);
    if (text) fields[k] = text;
  }
  return { fields, general: e === null || Object.keys(fields).length > 0 ? '' : errorText(e) };
}
