import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  canConfirmWithQuote, extrasKey, orderSelectedExtras, selectedExtrasAvailable,
} from '../src/components/screens/ReservationWorkflowScreen/bookingQuotePolicy.ts';

const water = 9; // a free service, so dropping it would not change the total
const parking = 1;

test('a selected service missing from the refreshed catalogue is kept in the request, not dropped', () => {
  assert.deepEqual(orderSelectedExtras([parking], [water, parking]), [parking, water]);
});

test('right after the catalogue refresh, before the form removes the service, confirmation is blocked', () => {
  const quotedExtras = [{ extraServiceId: parking, quantity: 1 }, { extraServiceId: water, quantity: 1 }];
  const quote = { key: 'same-form', extras: extrasKey(quotedExtras) };
  // Same form state and the same request as when it was calculated, but the free service left the catalogue.
  assert.equal(canConfirmWithQuote({
    quote, currentKey: 'same-form', requestExtras: quotedExtras, catalogIds: [parking], selectedIds: [parking, water],
  }), false);
});

test('a request whose services differ from the calculated ones cannot be confirmed, even with an equal total', () => {
  const quote = { key: 'same-form', extras: extrasKey([{ extraServiceId: parking, quantity: 1 }, { extraServiceId: water, quantity: 1 }]) };
  assert.equal(canConfirmWithQuote({
    quote, currentKey: 'same-form', requestExtras: [{ extraServiceId: parking, quantity: 1 }],
    catalogIds: [parking, water], selectedIds: [parking, water],
  }), false);
});

test('after the service is removed, the old calculation no longer applies; a new one does', () => {
  const oldQuote = { key: 'with-water', extras: extrasKey([{ extraServiceId: parking, quantity: 1 }, { extraServiceId: water, quantity: 1 }]) };
  const now = { currentKey: 'without-water', requestExtras: [{ extraServiceId: parking, quantity: 1 }], catalogIds: [parking], selectedIds: [parking] };
  assert.equal(canConfirmWithQuote({ quote: oldQuote, ...now }), false);
  const newQuote = { key: 'without-water', extras: extrasKey(now.requestExtras) };
  assert.equal(canConfirmWithQuote({ quote: newQuote, ...now }), true);
});

test('an unchanged form with every service still offered can be confirmed', () => {
  const extras = [{ extraServiceId: parking, quantity: 2 }];
  assert.equal(canConfirmWithQuote({
    quote: { key: 'k', extras: extrasKey(extras) }, currentKey: 'k', requestExtras: extras,
    catalogIds: [parking, water], selectedIds: [parking],
  }), true);
});

test('a catalogue that has not loaded yet is not treated as a removal', () => {
  assert.equal(selectedExtrasAvailable(undefined, [parking]), true);
});
