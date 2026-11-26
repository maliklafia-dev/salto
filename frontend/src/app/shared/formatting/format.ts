const decimal = (digits: number) =>
  new Intl.NumberFormat('fr-FR', { minimumFractionDigits: digits, maximumFractionDigits: digits });
const two = decimal(2);
const one = decimal(1);
const euro = new Intl.NumberFormat('fr-FR', {
  style: 'currency',
  currency: 'EUR',
  maximumFractionDigits: 0,
});
const integer = new Intl.NumberFormat('fr-FR');

export const pct = (value: number | null | undefined, digits = 2) =>
  value == null ? '–' : (digits === 1 ? one : two).format(value) + ' %';
export const signedPt = (value: number | null | undefined) =>
  value == null
    ? '–'
    : (value > 0 ? '+' : value < 0 ? '−' : '') + two.format(Math.abs(value)) + ' pt';
export const eur = (value: number | null | undefined) => (value == null ? '–' : euro.format(value));
export const millions = (value: number | null | undefined) =>
  value == null ? '–' : two.format(value / 1e6) + ' M€';
export const number = (value: number | null | undefined) =>
  value == null ? '–' : integer.format(value);
export const decimal2 = (value: number | null | undefined) =>
  value == null ? '–' : two.format(value);
export const label = (text: string | null | undefined) =>
  (text || '')
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/^./, (c: string) => c.toUpperCase());
export const dateTime = (iso: string) => {
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'medium' });
};
