## [0.8.3-alpha+1.21.1-neoforge]

See LAW.md.

For Minecraft 1.21.1 on NeoForge 21.1.233 or newer. Requires Java 21.

- Fixed a walking hitch on slabs with lowered decorations when Lithium 0.15.4 is installed. [#178](https://github.com/peetsamods/slabbed/issues/178)
- No Tree Punching Remastered rocks and thin decorations sit flush on supported Terrain Slabs surfaces. [#176](https://github.com/peetsamods/slabbed/issues/176)
- Reduced repeated support lookups during entity movement. [#174](https://github.com/peetsamods/slabbed/issues/174)

## [0.8.0-alpha+1.21.1-neoforge]

For Minecraft 1.21.1 on NeoForge 21.1.233 or newer. Requires Java 21.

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

## [0.6.12-alpha+1.21.1]

For Minecraft 1.21.1 on NeoForge 21.1.233 or newer. Requires Java 21.

### IMPROVED

- Reuse static column checks within each chunk section rebuild. In a focused moving-light test, this reduced CPU time inside the section compiler by about 30% compared with 0.6.7-alpha. Frame timing stayed close in that test; performance in other worlds and modpacks can vary. This is a partial improvement for [#92](https://github.com/peetsamods/slabbed/issues/92). Thanks to sewzrat for reporting the lag.

## [0.6.7-alpha+1.21.1]

See LAW.md — this changelog does not redefine the law.

For Minecraft 1.21.1 on NeoForge 21.1.233 or newer. Requires Java 21.

### FIXED

- The F3 Targeted Block readout follows the lowered block under the crosshair. Thanks to NSSCaptain for the original report on another game line ([#100](https://github.com/peetsamods/slabbed/issues/100)). Fluid targeting and Jade are unchanged.

### IMPROVED

- Reduce repeated height lookups while building block models: the same block's height is reused across seam checks, and ordinary terrain uses chunk-level absence checks for stored heights and anchors. Thanks to sewzrat ([#92](https://github.com/peetsamods/slabbed/issues/92)) and ALEILGOD ([#87](https://github.com/peetsamods/slabbed/issues/87)) for the redraw-lag reports. The new reuse step reduced CPU time by about 38% in a focused model benchmark against the preceding local implementation; this is not an overall FPS or modpack performance claim.
- Keep processing other block models when one foreign model rejects an eager query during model baking, and avoid querying wrappers owned by another renderer. Thanks to caohuuminhtrung ([#108](https://github.com/peetsamods/slabbed/issues/108)) for the crash report. This hardening is tested, but the report's exact crash still needs its stack trace and is not confirmed resolved.

## [0.6.1-alpha+1.21.1]

See LAW.md — this changelog does not redefine the law.

- Fence posts now meet a nearby slab ceiling across a half-block gap. The post keeps its placed height, and its visible connection can be targeted correctly.
- Placing a fitting post beneath a lowered slab now uses the available space correctly.
- Deep side placements follow the aimed face and stop at the actual landing surface.
- Placing supported blocks on farmland or dirt paths converts the support to dirt when appropriate; crops retain their farmland.
- Tilling or shovelling a lowered block preserves its placed height.
- Lowered campfire particles now rise from the visible fire.
- Refresh the first rendered frame immediately after a predicted placement.
- Reduce repeated client work by avoiding copies of unchanged height-marker data.

- Correct Sable single-block object lighting above lowered solid surfaces.
- Grass flicker at chunk boundaries remains under investigation; [#87](https://github.com/peetsamods/slabbed/issues/87) remains open.

Release labels now use major.minor.patch plus a maturity label, without numbered alpha or beta counters.

## [0.5.2-alpha.2] - Minecraft 1.21.1 (NeoForge)

The NeoForge 1.21.1 parity line now carries `0.5.2-alpha.2+1.21.1` (maintainer
ruling, 2026-08-30). The label follows the shared alpha series rather than the
line's own history: `0.5.2-alpha.1` is spent by another line's tagged release,
so this one adopts the next number instead of reusing it — the same rule that
previously skipped `0.5.1-alpha.1`. Released 2026-09-01 under the source tag
`release/neoforge-1.21.1-0.5.2-alpha.2`, with the same jar published to
Modrinth and CurseForge.

### Upgrade note

- Blocks that follow a lowered support but were placed before the flush-landing
  rule carry no stored height fact. Over deep supports these were previously
  clamped to a −1.0 offset; on first load in this version they seat flush on
  the real surface. This is a one-time visual shift to the intended permanent
  seating, not data loss.

### Placement and persistence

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
- Preserve inventory, custom-renderer, dynamic, and foreign composite model
  identity instead of wrapping models Slabbed does not own.
- Restore reciprocal fence, wall, and pane settlement immediately after a
  lowered placement without cascading unrelated neighbor updates.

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
- Placing against a deeply lowered surface can show a brief visual snap: the
  client first draws the block at vanilla height, then drops it to the correct
  flush landing when the server confirms. The final landing is correct.

### Verification

- Expand the clean NeoForge server suite to 258 required GameTests with a fixed
  independent count, permanent-placement controls, allocation guards, and exact
  runtime/source JAR allowlists.
- Add isolated physical-client routes for placement-height lifecycle, numeric
  visual ownership, Terrain Slabs, Snow! Real Magic, Smooth Steps, and deep-mode
  restart/reconnect behavior.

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
