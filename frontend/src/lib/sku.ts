/** SKUs start with a two-letter product type, e.g. KB-001 for a keyboard. */
export const productType = (sku: string) => sku.slice(0, 2).toUpperCase()
