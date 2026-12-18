/** Rules that keep a reservation from being confirmed with a calculation that no longer matches the form. */

export interface QuotedExtra {
  extraServiceId: number;
  quantity: number;
}

/** Stable key for the services and quantities a request carries, in the order they are sent. */
export function extrasKey(extras: QuotedExtra[] | undefined): string {
  return JSON.stringify((extras ?? []).map(({ extraServiceId, quantity }) => ({ extraServiceId, quantity })));
}

/**
 * Selected services in the order the form shows them (catalogue order). A selected service the catalogue no
 * longer lists is kept at the end instead of being dropped, so the request never silently differs from the
 * selection that was calculated; the server rejects it if it was deactivated.
 */
export function orderSelectedExtras(catalogIds: number[], selectedIds: number[]): number[] {
  return [
    ...catalogIds.filter((id) => selectedIds.includes(id)),
    ...selectedIds.filter((id) => !catalogIds.includes(id)),
  ];
}

/** True while every selected service is still offered; an unloaded catalogue is not treated as a removal. */
export function selectedExtrasAvailable(catalogIds: number[] | undefined, selectedIds: number[]): boolean {
  return catalogIds === undefined || selectedIds.every((id) => catalogIds.includes(id));
}

/**
 * A reservation may be confirmed only with a calculation made for exactly the services being sent, and only
 * while all of them are still in the catalogue. Anything else needs a new calculation first.
 */
export function canConfirmWithQuote(input: {
  quote?: { key: string; extras: string };
  currentKey: string;
  requestExtras: QuotedExtra[] | undefined;
  catalogIds: number[] | undefined;
  selectedIds: number[];
}): boolean {
  const { quote, currentKey, requestExtras, catalogIds, selectedIds } = input;
  return quote !== undefined
    && quote.key === currentKey
    && quote.extras === extrasKey(requestExtras)
    && selectedExtrasAvailable(catalogIds, selectedIds);
}
