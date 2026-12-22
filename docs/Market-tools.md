# Market tools

Install the same updated mod on clients and servers. The network protocol is now version 2. Existing auctions without extension counters and filled order IDs remain readable.

## Using the tools

* Open **Market tools** on the auction house header to manage buy orders, auto-bids, saved search alerts and bulk collection. Look for the coin icon on narrow screens.
* Open an auction and choose **Market tools** to see settled prices and seller statistics, set a spending limit, or inspect a receipt. Receipts are private to the seller and winning bidder. Seller counts reflect auctions retained by this world.
* When creating or relisting a lot, open **Market tools** to save or reuse the listing terms, or use suggested prices. Applying a suggestion or template never submits a listing.
* Page Up and Page Down move between tools. Tab and Shift+Tab move between controls. Escape returns to the previous dialog.
* To receive alerts, save a search under Filters and enable it under Search alerts. Notifications cover newly listed and relisted lots while online.

## Pricing and settlement

The price chart uses up to 30 recent successful payouts for the same item, components and quantity. It excludes bundles, self-sales and unpaid results. The suggested opening price is 80% of the median and the suggested buyout is 110%, rounded to whole dollars. The server still validates terms.

An auto-bid applies to a single public auction. A buy order purchases one matching single stack at the cheapest eligible public buyout at or below its limit. Orders can execute immediately. Neither instruction reserves the maximum. Each transaction uses the selected account and the ordinary authorization, escrow and settlement paths. Failed transactions stop the instruction. Removing an instruction leaves previously accepted bids in place.

Instructions pause offline and resume when the owner returns. Each player can have up to eight entries of each kind for orders, auto-bids and templates. A duplicate order for the same exact stack is rejected. Claim all processes eight lots per batch, checks eligibility again and uses Deliveries for overflow. If you disconnect, choose Claim all again when you return.

## Server settings

The common configuration uses the following keys under `[marketplace]`.

| Setting | Default | Effect |
|---|---|---|
| `autoBids` | true | Allow automatic bidding |
| `buyOrders` | true | Allow one-time buy orders |
| `priceHistory` | true | Enable comparable sales and price suggestions |
| `searchAlerts` | true | Notify online subscribers |
| `listingTemplates` | true | Save and apply listing terms |
| `antiSnipe` | false | Extend a public auction on a qualifying late bid |
| `snipeWindowSeconds` | 30 | Time before closing that qualifies |
| `extensionSeconds` | 60 | Seconds added to the current end time |
| `maxExtensions` | 3 | Maximum extensions per listing |

A self-bid, an increase by the current leader, a sealed bid or a buyout does not extend an auction. Extension counts persist through saves.

## Measurements

NeoForge GameTestServer measured the default 120-row page from snapshot creation through network encoding. Each size used five warmups and the median of 15 trials. The before and after runs omit a viewer, account lookup and personal tabs. The last column gives the range of medians from two additional integrated-server runs with a connected player and test bank. These measurements exclude transport, rendering, and full filtered searches.

| Active listings | Before | After | After with a player |
|---:|---:|---:|---:|
| 1,000 | 4.987 ms | 2.358 ms | 1.623–2.313 ms |
| 5,000 | 9.884 ms | 1.112 ms | 1.594–2.496 ms |
| 10,000 | 15.800 ms | 1.220 ms | 2.602–2.804 ms |

Changing one listing in the 10,000-listing run produced a 476-byte update versus 20,339 bytes for a full page. Measurements vary with JVM warmup, item data and player activity.

The native tests include competing bids, extension limits, saved-data reloading, receipts, stack matching and network round trips. Integrated client checks used a simulated banking service. Interrupted-save testing paired a stale pending order with a persisted filled auction. This covers that specific recovery path and does not guarantee atomic recovery across a real bank and world storage after a power failure.
