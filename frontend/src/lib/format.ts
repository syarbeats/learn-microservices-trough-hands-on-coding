// The services store plain amounts without a currency; the shop shows them as US dollars.
const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })
const dateTime = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' })

export const formatMoney = (amount: number) => money.format(amount)
export const formatDateTime = (iso: string) => dateTime.format(new Date(iso))
