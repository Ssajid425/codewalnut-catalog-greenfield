const usd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });
const count = new Intl.NumberFormat('en-US');

/** 10000 -> "$100.00". Prices are integer US cents. */
export function formatPriceCents(priceCents) {
  return usd.format(priceCents / 100);
}

/** 47064 -> "47,064" */
export function formatCount(value) {
  return count.format(value);
}
