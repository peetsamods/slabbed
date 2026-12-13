## [0.8.0-alpha+1.20.1-forge]

For Minecraft 1.20.1 on Forge. Requires Java 17. Tested with Forge 47.4.29.

### Settings

- Open Slabbed from **Mods → Slabbed → Config**, **Minecraft Options → Slabbed**, or with `/slabbed settings` and `/slabdy settings`.
- Change automatic slab stacking, full-block lowering, mixed slab materials, water placement, and flower pot height. The building previews update with each rule.
- Search for blocks by name or mod ID to exclude them from automatic height adjustments or limit adjustments to selected blocks. Existing builds keep their saved heights.
- In multiplayer, the settings screen shows the server’s placement rules. Server owners can set them in `config/slabbed.json`. Key bindings and the pause-menu reporting shortcut are personal settings.

### Building

- Crouch and click the exposed face of a slab with a different slab material to combine both halves in one block. Matching slabs still merge normally. Install the update on both the server and client to use mixed slabs in multiplayer.
- Pour water onto the exposed top of an upper slab over a full block to place the water above it. Click the side to waterlog the slab or choose **Waterlog** for vanilla behavior.
- Bind **Raise block** and **Lower block** in **Options → Controls → Key Binds** to adjust a recorded height in half-block steps. In multiplayer, these controls require Creative mode or operator level 2.

### Help, feedback, and About

- Find illustrated building tips and issue reporting in **Help**. The feedback and feature request forms let you review the GitHub draft before opening it and omit diagnostics and the mod list.
- The **About** page shares the maintainer’s note about how Slabbed began, how generative AI is used in development, and how to contribute.

## [0.6.1-alpha+1.20.1-forge]

See LAW.md — this changelog does not redefine the law.

- Fence posts now meet a nearby slab ceiling across a half-block gap. The post keeps its placed height, and its visible connection can be targeted correctly.
- Placing a fitting post beneath a lowered slab now uses the available space correctly.
- Reduce repeated client work by avoiding copies of unchanged height-marker data.

Release labels now use major.minor.patch plus a maturity label, without numbered alpha or beta counters.

## [0.5.2-beta.4] - Minecraft 1.20.1 (Forge)

See LAW.md — this changelog does not redefine the law.

### Fixes

- **Rails now slope to meet the rail next to them.** A rail's slope used to come from the grid alone:
  flat, or a full-block ramp toward the rail one cell up. A rail on a lowered block kept that same
  slope, so where a lowered rail met a flush one the two did not line up, and a ramp climbing onto a
  lowered rail was drawn at the full vanilla angle and floated half a block above it. Each straight
  rail now fits its slope to the rail it actually connects to: a lowered rail rises half a block to
  meet a flush neighbor, a ramp onto a lowered rail is only half as steep, and a lowered ramp onto a
  flush rail climbs a block and a half. The rail's outline and targeting box follow the same slope,
  so it can be selected where it is drawn. Each end of a rail answers only to the rail on its own
  side: the lower rail of a pair rises to the higher one, and a rail sitting half a block below both
  of its neighbors becomes a shallow V resting on its block in the middle. Curves are unchanged, a
  ramp's foot never lifts off its block, and a rail is never bent more than a block and a half in
  one cell, so those seams keep the small step vanilla always drew. No stored height moves: only
  the drawn slope between two heights follows the neighbor, the way vanilla's own rail shape
  already does (maintainer ruling, 2026-09-28). Minecarts still ride the grid and re-seat cell by
  cell; following the drawn slope is a separate change.

- **Powered rails on lowered blocks take power from what touches them.** A powered rail on a slab
  sits one grid cell above the slab but is drawn inside the slab's cell, so a torch, wire or lever
  standing beside the slab, visibly touching the rail, was a diagonal to the game and never powered
  it, and an unpowered powered rail is a brake. A lowered powered rail now also listens at the cell it
  is drawn in — beside it and under it, so a torch under the slab works like a torch under a full
  block — both for its own power and when it passes power along a chain of powered rails, and a
  change beside the slab reaches the rail. A rail drawn in its own cell behaves exactly as before.

- **Redstone dust now carries power down a lowered half-step.** A wire on a slab sits one grid cell
  above the slab but is drawn inside the slab's cell, half a block above the wire beside the slab.
  The two looked joined, and power climbed from the lower wire onto the slab, but it never came back
  down: the game only steps down past a full block, so the lower wire looked under the slab and never
  at the wire drawn on top of it. A wire now also reads the wire drawn in the cell beside it, so a
  line of dust runs down a staircase of slabs as well as up it. A wire on a top slab or on glowstone
  keeps vanilla's one-way step, and two wires drawn more than a block apart stay unconnected
  (maintainer ruling, 2026-09-28).

## [0.5.2-beta.3] - Minecraft 1.20.1 (Forge)

Hotfix for a server stall while newly generated areas restore paintings or item frames.

### Fixes

- **Opening newly generated areas that contain paintings or item frames no longer freezes the game.**
  When a chunk finished generating, restoring the decorations saved in it asked for the chunk's blocks
  through a lookup that could wait for the chunk to finish loading, from inside the very load it was
  waiting on, and the server thread stalled for good. Slow terrain generation made it far more likely.
  Restoring a decoration now only uses lookups that answer "not ready yet" instead of waiting, keeps
  any height already saved with it, and otherwise takes its height on a later tick once its area is
  actually there. Decorations from before the remembered-height change, and ones placed by world
  generation, get their height the same way: a one-time migration, never a re-derivation of a saved
  height.

## [0.5.2-beta.2] - Minecraft 1.20.1 (Forge)

Hotfix for 0.5.2-beta.1, which failed to start in a real launcher (see the Forge fixes below).

### Placement

- A deep side placement lands on the real surface, never inside it (maintainer
  ruling, 2026-09-02). Clicking a lowered block's side face still lands the
  new slab at the height of the face you aimed at, but when the landing cell
  has solid ground directly under it the slab now seats on that ground — flush
  over a full block, exactly where a click on the ground itself would put it —
  instead of being recorded a full block deep inside the dirt. Side placements
  over open air keep following the aim all the way down.
- **Paintings hang where you see the block, and hung things remember it.** A painting placed on
  a lowered block's visible face hung at normal grid height, floating above the surface it was
  aimed at; it now hangs on the drawn face like item frames already do. And both frames and
  paintings now remember the height of the face they were hung on: it is decided once, when you
  hang them, saved with the world, and never re-read from the wall afterwards. Rebuilding the wall
  behind a frame at a different height moves the wall, not the frame (maintainer ruling,
  2026-09-13: where you place it is where it stays applies to everything hung on a wall). Frames
  and paintings from an older save take their height from their wall once, the first time they
  load, and remember it from then on. Under the hood only the clickable box and the drawing move;
  the entity's real position stays on the grid, so support checks keep judging the right block.
- **A lowered slab that changes kind in place keeps its height.** A terrain-slab compat mod's grass
  slab turns into a dirt slab when you cover it, the way vanilla grass turns to dirt. On a lowered
  stack the converted slab popped back up to grid height and sank into the block above it, because
  the change of block kind was treated like the slab leaving its cell. A block that changes kind but
  keeps its shape is the same thing you placed, so it now keeps its height (maintainer ruling,
  2026-09-13). A change of shape — a slab becoming a carpet, a full block becoming a slab — still
  counts as a new block and starts over.

### Forge

- **Starts in a real launcher again.** 0.5.2-beta.1 crashed on startup in a Modrinth or CurseForge
  profile while running fine in the development client. The crosshair-targeting patch named the
  1.21 form of the game's aiming method, which does not exist on 1.20.1, so the patch could not be
  resolved once the game's names were obfuscated. It now names the 1.20.1 method.
- **Loads alongside Terrain Slabs again.** The bundled MixinExtras library was declared with a
  version range that could not overlap the one Terrain Slabs asks for, so Forge refused to load the
  two mods together. Slabbed now bundles MixinExtras 0.5.5 with a range that overlaps.

## [0.5.2-beta.1] - Minecraft 1.20.1 (Forge)

**Slabbed's first Forge release!** The mod has lived on Fabric and NeoForge
until now — this build brings the full 0.5.2 behavior set to Forge 1.20.1,
seeded from the NeoForge 1.21.1 `0.5.2-alpha.2` release and verified by the
same test suite, grown to 265 tests on this line. The beta label reflects that
the shared alpha numbers 1-4 are spent and that this is a first public build
on a new loader.

### Upgrade note

- Blocks that follow a lowered support but were placed before the flush-landing
  rule carry no stored height fact. Over deep supports these were previously
  clamped to a −1.0 offset; on first load in this version they seat flush on
  the real surface. This is a one-time visual shift to the intended permanent
  seating, not data loss.

### Placement and persistence

- Placing onto a dirt path or farmland converts it to dirt first (maintainer
  ruling, 2026-09-01), so the placed block sits at normal height instead of
  settling onto the trampled block's slightly-lower face. Vanilla does this
  only for solid full blocks; Slabbed extends it to every placement it
  manages.
- Store the exact signed half-step chosen by a real placement, persist it with
  its chunk, synchronize it to clients, and keep it permanent through neighbor
  updates and support removal.
- Keep the legal interaction envelope at `−3.0` and reject aims or prospective
  landings deeper than it before block, fact, item, event, or chunk-dirty
  mutation. A `−2.5` landing is inside the envelope and is accepted.
- Guard server-world shape resolution off the server thread to prevent chunk
  loading from lighting and other background workers.

### Rendering and physics

- Resolve model, outline, raycast, collision, culling, and client refresh from
  one numeric placement height, including the legal `−3.0` boundary.
- Campfire crackle, smoke column, and cooking smoke emit from the campfire's
  drawn height, joining torches, levers, and candles.
- Item frames and glow item frames hang on their support's drawn face
  (maintainer ruling, 2026-09-01: hung decorations obey WYSIWYG). A frame
  aimed at a lowered block's visible face previously hung a full block above
  it. Paintings are not yet covered.
- Preserve inventory, custom-renderer, dynamic, and foreign composite model
  identity instead of wrapping models Slabbed does not own.
- Restore reciprocal fence, wall, and pane settlement immediately after a
  lowered placement without cascading unrelated neighbor updates.
- A chain hanging below an ordinary (non-slab) lowered block now follows that
  block's exact drop, matching what already hung correctly further down the
  same chain (maintainer ruling, 2026-09-01). Previously the chain segment
  itself stayed at grid height, so the lowered block above visibly descended
  into it. A chain under a lowered TOP/DOUBLE slab is unaffected: that case
  keeps its own dedicated flush treatment.

### Compatibility and vanilla ownership

- **Terrain Slabs slabs you place now act like their vanilla counterparts.** A
  Terrain Slabs slab that a player places gets the same locked-in height as a
  vanilla slab: it seats on lowered supports, cantilevers at the matching
  height, stacks and descends once per course, supports what stands on it, and
  is no longer silently refused or left floating at grid. Natural Terrain
  Slabs terrain generated by the world is deliberately untouched — it never
  receives a placed height and keeps rendering exactly as Terrain Slabs made
  it, which is what protects terrain from see-through seams. Verified against
  the real Terrain Slabs 3.1.2 data: that mod applies no offset of its own to
  any slab, so there is nothing to collide with.
- Add isolated integration coverage for Terrain Slabs, Sable moving-world
  targeting, Snow! Real Magic composite rendering, and Smooth Steps movement
  and camera convergence.
- Preserve Create inventory-model identity while keeping world block-state
  models eligible for Slabbed rendering.
- Return redstone connection topology and free-floating chain survival to
  vanilla behavior, and prevent spawning on bottom-like slab surfaces.

### Sight, projectiles, and blast

- Arrows, spectral arrows, and tridents strike the drawn shape of a lowered
  block instead of its original full-height box.
- Mob line of sight respects the drawn solid half of a lowered block: a mob no
  longer sees a target through geometry that is visibly solid.
- Explosion exposure is measured against drawn shapes, so cover from a lowered
  block matches what is rendered.
- The empty space a lowered block has visibly vacated is clear in return:
  arrows fly through it, mobs see through it, and explosions reach through it,
  instead of the block's original full-height box still acting solid there
  (maintainer ruling, 2026-08-31). A normal, unshifted block is unaffected.
- Independent kill switches: `-Dslabbed.arrowOffsetClip=false` and
  `-Dslabbed.sightOffsetClip=false` (the latter reverts sight and blast
  together without touching arrows). Each switch restores full vanilla
  behavior for its consumers — both the drawn-solid blocking and the
  vacated-band clearing.

### Save-scoped deep mode

- Add explicit absent, disabled, enabled, and unknown-future consent states.
  New and legacy saves remain shallow by default; unknown data fails closed.
- Add the server-owned `/slabbed deep-mode status|enable|confirm|cancel` flow
  with owner-level permission, a replay-safe confirmation window, and one-way
  save-wide activation.
- Synchronize consent to clients, refresh the active renderer, reset to shallow
  behavior on logout, and retain the state through restart and save copies.

### Known limitations

- Mob path planning, Breeze aim, long-jump clearance checks, and firework
  blasts still measure the unlowered box; they query block shape outside the
  compensated entry points.
- Fire burning on a lowered support still draws at grid height, floating above
  the visible surface. Present on every line.
- A deep placement can still show a sub-frame residual of the old visual snap
  when a mesh rebuild is already in flight at the moment of placement; the
  race itself is closed and the residual is a single stale frame at most.
- The visual snap on a deep placement is fixed at the source (maintainer
  ruling, 2026-09-01): the render refresh that used to depend on the server
  round trip now fires the moment the client records its own prediction, so
  the first drawn frame already reads the predicted height instead of racing
  vanilla's own mesh rebuild. Live confirmation is still owed — a real
  placement, not a command-authored one, is the only thing that exercises the
  path this closes.

### Forge 1.20.1 port

- Replace NeoForge data attachments with a chunk capability and an explicit
  sync channel: whole marker buckets and the placement map on chunk watch, a
  constant-size delta per placement. Chunks with no Slabbed data send nothing,
  and every client-visible height fact is published to render workers under a
  single copy-on-write discipline.
- The sync channel is optional in both directions (maintainer ruling,
  2026-09-01): a client with Slabbed joins vanilla and non-Slabbed servers,
  and a Slabbed server accepts vanilla clients. Without the channel no height
  facts arrive and every block resolves to its geometric height. Two Slabbed
  installs at different wire versions still refuse to pair.
- Persist deep-mode consent through the level's own saved data. A Forge level
  capability is never serialized by the engine, so the seeded design would have
  reset consent on every restart.
- Keep world generation alive when mob-spawn collision checks resolve heights
  near a generation region's edge; evidence outside the bounded region declines
  to flush instead of crashing the generator.
- Stop the wrapped Forge block registry allocating on every height resolution;
  the hot path now matches the reference line's allocation exactly.
- Ship MixinExtras inside the jar, which Forge 1.20.1 does not bundle.
- Terrain Slabs integration on this line targets releases up to 3.1.1, the
  newest 1.20.1 build publishing the block data the integration reads; newer
  1.20.1 releases of that mod are documented as unsupported.
- The isolated physical-client proof routes for Sable, Snow! Real Magic,
  Smooth Steps, and deep-mode restart behavior are not carried to this line.

### Verification

- Run the full 265-test server suite on Forge 1.20.1 with the independent
  suite-count gate and the closed-world placement-writer gate, all green from a
  clean run directory.
- Grow the shared test fixture so every deep test lane lies inside the region
  the framework isolates; the prior size let a neighboring test's structure
  satisfy an occlusion control for the wrong reason.

Placement permanence is governed by [LAW.md](LAW.md).

## [0.4.2-beta.2] - Minecraft 1.21.1 (NeoForge)

Carries the 0.4.2 parity-candidate work for this port plus a render-path
performance cleanup. Build metadata corrected from `+26.2` (inherited from the
26.2 parity port it was derived from) to `+1.21.1`, the actual target Minecraft
version; this is a relabel only and does not affect version precedence.

### Performance
- Removed always-on per-block work from the chunk-mesh render path: the
  full-mesh-bounds diagnostic sampler no longer does a block-registry lookup,
  ~6 string allocations, and an atomic increment per block before checking its
  (production-off) trace flag — that work and its per-vertex bounds loop are now
  skipped entirely unless the trace is armed. Render trace flags are read once at
  class-load instead of per block; `render.offset.trace` (which client gametests
  toggle at runtime) stays live but is gated cheap-first. Zero behavior change;
  matters most under Sodium, which routes all block geometry through this path.
  (This is the generalized form of the Fabric 1.21.1 per-block-trace lag; the
  exact Fabric cause — per-block reflection on a release-excluded class — is
  structurally absent on NeoForge.)

## [0.4.0-beta.3] - Slabbed 0.4.0 Beta 3 / Minecraft 1.21.1

The Minecraft 1.21.1 port, with a rebuilt targeting path. Consolidates the
slab-lowering, placement, and visual-contact work since 0.2.0-beta.4.

> Version note: this port moves from `0.2.0-beta.4` directly to `0.4.0-beta.3`;
> the intervening `0.3.x` and `0.4.0-beta.1`–`beta.2` tags belong to separate
> Slabbed branches and are not part of this 1.21.1 line.

### Targeting
- Replaced the old DDA "rescue" retargeter with an offset-aware nearest-hit raycast, so the crosshair selects and breaks exactly the block you are pointing at on lowered/offset shapes — no more sideways mistargeting. Fence/wall/pane and lowered-block outlines are kept consistent with their rendered shape so the raycast can't target a phantom.

### Fixed
- Adjacent side slabs beside a lowered full block stay visually lowered and merge flush (no seam/float across the height step).
- Decorative hangers — lanterns, soul lanterns, spore blossoms, hanging roots, pale hanging moss — follow a lowered support block down instead of clipping into it. Chains excluded; top-slab `+0.5` adherence preserved.
- Powder snow is never lowered onto slabs (it is a full terrain cube, not a thin top layer), fixing the snowy-terrain see-through step.
- Lowered top-slab lower-edge side placement lands flush in the aimed visual half; a slab placed onto a compound/lowered stack targets the visible owner's top.
- Fence, wall, and pane connections no longer draw across a Slabbed height step.
- Lowered trapdoor seam resolves from the correct block-state authority.

### Developer
- `/slabdy` overlay: a toggleable HUD readout of the targeted block's source and visual offset, now off by default in release/profile launches.

### Known limitations
- A face-culling / shadow artifact beside a lowered full-block ↔ vanilla-slab boundary is deferred to a later render/culling slice.
- Full Terrain Slabs named-surface support (lowering objects onto Terrain Slabs surfaces) is not in this build; Terrain Slabs blocks are kept un-offset (no ghost terrain) and otherwise behave as vanilla support.
- No all-item or all-partial-block support claim is made for this beta.

## [0.2.0-beta.4] — Slabbed 0.2.0 Beta 4 / Beta 4

### Highlights
- Major slab-supported object targeting/contact stability pass covering:
  - floor torch
  - candle
  - flower pot
  - button
  - trapdoor
  - door
  - fence
  - wall
  - fence gate
  - chain
  - lantern
- This final public beta.4 slice locks the beta.4 runtime/metadata on `0.2.0-beta.4` after non-blocking final proof checks.

### Known limitation
- `SLAB_PLACEMENT_LANE_JUMP_DEFERRED_NO_NAMED_LEGAL_LANE`
- panes/carpet/thin top layers are not covered by SBSBS matrix
- No all-item support claim is made for beta.4

### Credit
An external PR investigation into hitbox selection, ghost rendering, slab
placement edge cases, and bounded depth helped shape the Beta 4 compound-lane
decisions and release guardrails. The PR was not merged directly:
https://github.com/peetsamods/slabbed/pull/8

## [0.2.0-beta.2] — Side-Slab Torch Stability

### Fixed
- Fixed adjacent side slabs beside lowered slab-supported full blocks so they remain visually lowered.
- Fixed repeat-click / double-slab behavior on adjacent lowered side slabs.
- Fixed floor torch placement, selection, and flame particle behavior on BS-FB-0.5S setups.
- Fixed wall torch flame particles floating above lowered torch visuals.
- Removed forced ghost wireframe debug boxes from normal runClient.
- Corrected a stale server proof so ordinary full blocks lowering onto slabs is protected as intended behavior.

### Improved
- Added proof coverage for adjacent side-slab dy inheritance.
- Added proof coverage for floor torch compound dy and selectable comfort.
- Preserved known no-rescue boundaries for chain and crafting table.
- Enforced release artifact purity by excluding dev/debug tooling from the public jar.

### Known note
- Floor torch selection on BS-FB-0.5S may reach slightly downward into the supporting slab area; accepted because breaking that support would break the torch anyway.

## [0.2.0-beta.1-hotfix.1]
### Fixed
- Restored stable selection outline/hitbox behavior for slab-supported functional blocks.
- Removed experimental/debug instrumentation (no [SHAPES]/[RAYCAST_EMPTY]/DIAG_FALLBACK/CrosshairTargetRedirectMixin/RaycastShapeDebugMixin on this hotfix line).

### Known issues
- Ghosting in complex slab+block stacking remains; not addressed in this hotfix.

## [0.1.1-alpha]
### Added / Changed
- Sodium-compatible rendering: FRAPI quad vertex translation so block models visually align with slab top surfaces (no Indigo/Indium required).
- Generic model wrapping approach: slab Y-offset determined at render time via SlabSupport single-source-of-truth.

### Fixed
- Torch + common block model visual alignment on slab tops under Sodium.

### Known issues
- Redstone on slabs: visual/connection edge cases remain (down-step and power propagation still under investigation).
- Hanging support under top slabs: needs explicit in-game verification/triage for any remaining blocks beyond lanterns.

---

*👾 Changelog written by Claude, proofread and edited by me.*
