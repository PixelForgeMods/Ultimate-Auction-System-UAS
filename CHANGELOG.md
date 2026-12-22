# Changelog

## 1.2.0 - 2026-12-22

**Upgrading to 1.2.0**

Back up the world and install UAS 1.2.0 on the server and every client. The network protocol has changed. This release requires Minecraft 1.21.1, NeoForge, Java 21 and Ultimate Banking System 2.1.1 or newer.

### Market tools

- Added charts for up to 30 completed sales of matching stacks, with average and median prices and suggested opening bids and buyouts.
- Added seller profiles, private transaction receipts, listing templates and alerts for saved searches.
- Added automatic bidding up to a spending limit and one-time buy orders for the cheapest eligible matching stack. Both pause while the player is offline.
- Added optional anti-sniping with a configurable time window, extension length and extension limit. It is off by default.
- Added Claim all to collect wins and unsold lots in batches, with overflow sent to Deliveries.

### Auction House and displays

- Reworked browsing, bid history, item selection, auction creation, account selection and confirmation dialogs. Improved tooltips, keyboard controls and sound feedback.
- Added live updates and synchronized fees, bid increments and auction durations with the server.
- Updated the Auction Teller and terminal models. Improved display targeting, outlines and interaction with large displays.
- Fixed overlapping labels. Recognized legacy UAS labels and marker blocks are cleaned up as chunks load.
- Fixed the Auction House pausing the single-player server and updated English, Dutch, German and French translations.

### Performance and reliability

- Reduced repeated auction scans, display rendering work and network traffic. Live updates reuse unchanged listing data.
- Added a check for completed buy orders when loading an older order record to prevent duplicate purchases.
- Added Minecraft tests for competing bids, extension limits, matching stacks, receipt privacy and network updates.

## 1.1.1 - 2026-08-28

- Restored the UAS remote auction API required by the Ages of War economy bridge.
- Added binary-compatible auction snapshots, delivery snapshots, and idempotent bid, buyout, and cancellation commands.

## 1.1.0 - 2026-08-28

- Added auction display blocks with configurable display types, auction selection, custom sizing, hologram support, and editable item-model transforms.
- Added the in-game display editor with position, rotation, scale, spinning, spectator protection, and interactive transform controls.
- Added custom auction-display hover UI with bundle current-item details and item-detail previews.
- Added live UAS auction leaderboards to NeoEssentials for seller revenue, buyer spending, auctions listed, and auctions won.
- Updated UAS to UBS `2.1.1` or newer and migrated auction alerts to the UBS Alert v2 notification API.
- Kept NeoEssentials as an optional integration; UAS continues to require UBS for auction settlement.

## 1.0.3 - 2026-06-11

- Added a UBS web admin dashboard for UAS with Overview, Auctions, Players, Moderation, Recovery, and Audit pages.
- Added UBS dashboard KPI cards, alert panels, charts, tables, and action forms backed by UAS admin snapshots.
- Added web admin actions for force-cancelling auctions, retrying failed settlements, releasing recovery entries, applying/revoking auction-house player bans, and editing banned auction entries.
- Reused the existing in-game admin dashboard data, audit log, recovery storage, and config save paths so web admin changes stay consistent with in-game tools.

## 1.0.2 - 2026-06-10

- Raised the required UBS dependency to `2.1.1` so UAS uses the latest UBS release and its Alert v2 notification API.

## 1.0.1 - 2026-06-09

- Fixed the create auction flow so dismissed modal widgets cannot remain visible without the modal frame while waiting for the server confirmation snapshot.

## 1.0.0 - 2026-06-09

- Added the Auction House GUI for browsing, bidding, buying out, claiming, watching, and managing auctions.
- Added UBS-backed listing fees, bid escrow, buyouts, refunds, payouts, sales tax, alerts, and failed-settlement recovery.
- Added bundle auctions, reserve prices, sealed-bid auctions, relisting, delivery storage, saved searches, and mod/category/price/time filters.
- Added the admin dashboard for auction inspection, player moderation, economy reports, suspicious activity, banned items, recovery storage, and audit history.
- Added the Auction Teller NPC and retained the legacy Auction Terminal block for existing worlds.
- Added multilingual UI files for English, Dutch, German, and French.
