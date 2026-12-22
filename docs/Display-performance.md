# Auction display performance review

## What changed

The starting working tree included a marker-block experiment and native text displays. A maximum-size 16 × 16 × 16 display could fill 4,095 other cells. The block-break and outline handlers also looked for a root by testing up to 4,096 positions, even for ordinary blocks. The client periodically searched 81 chunks. Each server refresh copied the auction map, filtered and sorted listings, copied bundle stacks, and sent a block update even when nothing had changed.

* `DisplayTargets` indexes loaded roots by chunk on each level. The client and server test the same dimensioned, walk-through box. The outline, hover card and click share the client result. A nearer solid block takes priority. From inside the box the player can target an exit face within reach.
* `DisplayAuctions` selects the three ranked listings in one pass. The auction house reuses that result until a mutation or expiry. Manual selection and a current random selection use direct lookups. Each display owns its rotation and random state. Only the displayed stack is copied.
* `AuctionDisplayRenderer` draws a label from the root and updates its countdown locally. Previously, a UUID lookup could miss a saved label if the entity loaded later or in another chunk. A replacement could then persist beside the original. There is now no server label to spawn, track or save.
* The editor batches drag changes, uses a local camera, and sends the final pending transform on close. Auction screens reuse dashboard groups and sorted bid history. Player snapshots skip unrelated inactive history and reuse conversions across tabs.

## Measurements

The local NeoForge GameTest server ran five batches per version under Java 21 with UBS 2.2.2. Each batch created 1,000 active single-item listings and 100 fresh highest-bid display objects. Timing and allocation counters covered their first server refresh, excluding fixture construction. The returned highest price was 1,000 in each batch.

| Median per batch | Starting working tree | After display changes |
| --- | ---: | ---: |
| Server thread elapsed time | 49.16 ms | 1.66 ms |
| Allocated bytes on that thread | 20,229,880 | 193,568 |

This synthetic check used detached block entities and a real server level. It includes the old label creation cost. It excludes normal chunk tracking, player network load, client rendering and any long-running server workload. It cannot predict live TPS or FPS. The initial 3 × 3 × 3 world test created 25 extra blocks in available cells. The revised test creates zero.

## In-game rendering benchmark

This comparison starts after removing server text entities and marker blocks. The previous renderer already drew the labels on the client. A short 100-display diagnostic averaged roughly 400 FPS with all visuals, 510 with only labels, 1,210 with only items and 2,560 with both disabled. The measurements below use all visuals.

| Displays | Renderer | FPS | 1% low FPS | ms/frame | Added ms/frame | TPS | ms/tick |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 0 | Previous | 2,486.3 | 697.7 | 0.402 | 0.000 | 20.00 | 0.746 |
| 0 | Cached | 2,441.9 | 732.5 | 0.410 | 0.000 | 20.00 | 0.746 |
| 50 | Previous | 645.0 | 278.1 | 1.550 | 1.148 | 20.00 | 0.859 |
| 50 | Cached | 1,894.0 | 600.8 | 0.528 | 0.118 | 20.00 | 0.791 |
| 100 | Previous | 357.3 | 146.3 | 2.798 | 2.396 | 20.00 | 0.945 |
| 100 | Cached | 1,717.5 | 591.1 | 0.582 | 0.173 | 20.00 | 0.785 |

At 100 displays the additional frame time fell by 92.8%. Each build uses its own empty scene as the baseline. The empty scene varied by -1.8% between builds. Absolute FPS depends on other activity and the rest of the scene.

* Minecraft 1.21.1 on NeoForge 21.1.230 with an integrated server, Java 21 and UBS 2.2.2. Ryzen 5 7500F and RTX 5070, 1920 × 1080, Fancy, uncapped, VSync off, no shaders, FOV 70, render distance 8 and simulation distance 6.
* The same stationary player looked at a 10 × 10 grid of spinning displays 28 blocks away. The 50-display scene used alternating grid positions. There were 1,000 active auctions, ten vanilla item types and an even mix of five display modes. Several displays can select the same auction.
* Each client warmed up with 100 displays for 20 seconds. Run order was 0/50/100, 50/100/0, 100/0/50. Each stage settled for 100 ticks, then recorded 400 ticks. Native Minecraft screenshots were taken during settling. The isolated benchmark counted renderer calls on every frame, checked the camera and viewport, and sampled NeoForge frame and server tick events. Each row pools the three runs for that count. The 1% low is the reciprocal of the mean of the slowest 1% of frame intervals. Tick times exclude server sleep.
* No bidding, player movement or multiplayer traffic was simulated. A fixed wall of common items benefits from reuse. Modded items, glints, resource packs, dense terrain and shader mods may behave differently.

### Client cache behavior

`AuctionDisplayRenderer` shares a label mesh by title, price, bidder, remaining seconds and empty state. `DisplayMeshBatch` groups draws by render type, keeping the camera transform and model spin independent of the mesh. Eligible single-layer vanilla items share geometry by item, light and tint. The batch transforms the shader light directions for spinning items. Overrides, foil, blocks, complex models, special buffer sources and geometry near fog use vanilla rendering. The client retires unused buffers after 60–119 world frames and clears them on resource reload or logout.

## Upgrade and verification

Update server and clients together. The old spectator-mode packet has been removed. Back up the world before upgrading. Existing display roots retain their settings. As chunks load, the mod clears the old UAS marker block and skips saved text entities matching the old UAS style and translation keys. Custom or altered labels that no longer match are left alone.

The Gradle `test` and `runGameTestServer` tasks cover localization, auction behavior, migration, targeting, selection changes and opening listings past the default browse page. The client check used a disposable world, a 3 × 2 × 2 manual display, a stack of five diamonds, GUI scale 2 and a 1100 × 700 game window.

## Remaining costs

`AuctionHouse` still combines settlement, persistence, search and dashboard construction. The player browse path still builds summaries for active listings before filtering, and the wire format repeats listings across tabs. The admin view processes historical listings. Profile those paths with a representative auction database before changing pagination, the packet format or the settlement lifecycle.
