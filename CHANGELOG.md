## [0.9.4-alpha+26.4.1-fabric]

See LAW.md.

For Fabric on Minecraft 26.4.1. Requires Java 25, Fabric Loader 0.20.1 or later and Fabric API 0.170.1 or later.

- Added a separate build for Minecraft 26.4.1, including support for lowered-block rendering, the settings and issue-report screens, and mixed-slab placement sounds and material synchronization.

## [0.9.3-alpha+26.4-fabric]

See LAW.md.

For Fabric on Minecraft 26.4. Requires Java 25, Fabric Loader 0.20.1 or later and Fabric API 0.170.1 or later.

- Added support for Minecraft 26.4, including lowered-block rendering, settings and issue reporting.
- Updated mixed-slab placement sounds and the way both slab materials are sent to clients.

## [0.9.2-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3.

- Fixed newly placed angled Create Fly chutes rendering one block too low against another chute on Fabric 26.3. #187
- Closed the gap between a lowered vertical chain and the flush chain above it while preserving both placement heights. #189

## [0.9.1-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

- On Minecraft 26.3, the outline and block interactions follow the Shoulder Surfing Reloaded camera again, including when aiming at the lower part of a lowered block. First-person aim works as before. Verified with Shoulder Surfing Reloaded 5.4.0 and 5.4.1. [#183](https://github.com/peetsamods/slabbed/issues/183)

## [0.9.0-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

- Choose **Use vanilla placement** in Slabbed’s Building settings on a supported multiplayer server. It puts your new blocks on the normal grid while other players can keep the server’s Slabbed placement rules. Existing builds keep their positions. The server and client both need this version. [#173](https://github.com/peetsamods/slabbed/issues/173)
- Cushions on lowered blocks keep their sides and lose the flickering underside with Backport 26.3 Update 1.0.9 on Fabric 26.2. [#181](https://github.com/peetsamods/slabbed/issues/181)
- Minecarts tilt smoothly when they enter and leave slopes on lowered rails. [#166](https://github.com/peetsamods/slabbed/issues/166)
- Held items stay lit above deep lowered stacks when the drawn surface is exposed to light. [#149](https://github.com/peetsamods/slabbed/issues/149)

## [0.8.0-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

### Settings

- Open Slabbed from Mod Menu’s **Configure** button, from **Minecraft Options → Slabbed** when Mod Menu is absent, or with `/slabbed settings` and `/slabdy settings`. The building previews update as you change each rule.
- Toggle automatic slab stacking, full-block lowering, mixed slab materials, and water placement. Choose whether newly placed flower pots sit flush or keep the vanilla gap.
- Search for blocks by name or mod ID to exclude them from automatic height adjustments or limit adjustments to the blocks you select. Saved placements keep their positions. [#3](https://github.com/peetsamods/slabbed/issues/3), [#10](https://github.com/peetsamods/slabbed/issues/10), and [#85](https://github.com/peetsamods/slabbed/issues/85)
- In multiplayer, the settings screen shows the server’s placement rules. Server owners can set them in `config/slabbed.json`. Key bindings and the pause-menu reporting shortcut are personal settings.

### Building

- Crouch and click the open face of a slab with a different slab material to combine both halves in one block. Matching slabs still merge normally, and Offgrid can continue to handle its own mixed slabs.
- Pour water onto the exposed top of an upper slab over a full block to place the water above it. Click the side to waterlog the slab, or choose **Waterlog** in Settings to use vanilla water placement.

### Help, feedback, and About

- Find the height-adjustment keys, illustrated Field Guide, and bug reporter in the settings menu.
- Send a feature suggestion or share feedback with Peetsa. Both forms let you review exactly what goes into a GitHub draft and include no diagnostics or mod list.
- The About tab includes a note from Peetsa about how Slabbed began, how she uses generative AI, and how to contribute.

## [0.7.5-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

### FIXED

- New item frames and glow item frames sit flush on bottom slabs and hang directly under top slabs. Their clickable area moves with them, including after you reopen the world. [#97](https://github.com/peetsamods/slabbed/issues/97) and [#127](https://github.com/peetsamods/slabbed/issues/127)
- The game checks for a second frame at the same visible spot, including on lowered slabs.

Frames that already have a saved position keep it. To move an old floating frame onto the slab, take it down and place it again.

## [0.7.4-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

### FIXED

- Fixed a startup crash with Modern Minecarts on Minecraft 26.2. Carts still follow lowered rails. Tested with Modern Minecarts 1.3.1. [#168](https://github.com/peetsamods/slabbed/issues/168)
- Fixed trapdoors dropping half a block as they open and close under top slabs with Fancy World Animations 1.3.12 on Minecraft 26.3. Lowered fence gates also stay aligned. [#169](https://github.com/peetsamods/slabbed/issues/169)
- Fresh snow now rests on lowered top slabs, double slabs and full blocks. With Terrain Slabs, snow skips a lowered bottom slab where it would otherwise float. Existing snow is unchanged. [#172](https://github.com/peetsamods/slabbed/issues/172)

Thanks for the reports and for sharing your setups!

## [0.7.3-alpha+26.2-26.3]

See LAW.md.

For Fabric on Minecraft 26.2 and 26.3. Requires Fabric API and Java 25.

### FIXED

- Stairs now go upside down when you click the upper half of the visible side of a lowered block. Thanks to Jetfired for the report! [#161](https://github.com/peetsamods/slabbed/issues/161)
- Water buckets aim at the lowered block you can see. Empty buckets also respect lowered blocks that are in the way when you scoop water. Thanks for reporting this one too, Jetfired! [#162](https://github.com/peetsamods/slabbed/issues/162)
- Trapdoors now sit in the upper or lower half you actually clicked on a lowered block. Thanks to Nektar94 for the trapdoor report. [#163](https://github.com/peetsamods/slabbed/issues/163)
- Both halves of a newly placed straw bed sit level on a lowered slab surface in Minecraft 26.3. Thanks to motss45 for catching the floating half! [#164](https://github.com/peetsamods/slabbed/issues/164)

## [0.6.11-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

### FIXED

- Prevent a chunk-rendering crash with Sodium and Continuity when blocks are lowered or meet blocks at a different stored height. The existing glass-model height correction is retained. Thanks to Skwishyat for the crash log and details ([#126](https://github.com/peetsamods/slabbed/issues/126#issuecomment-6571308366)).

This addresses the reproduced Sodium/Continuity rendering failure. The cause of the original Minecraft 26.2 world-entry freeze report remains unconfirmed.

## [0.6.10-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

### FIXED

- Glass drawn by Clean and Clear Glass keeps its stored height on slabs, aligning the model with the selection outline. The height shift runs once after late model replacements. Thanks to W0lvif ([#122](https://github.com/peetsamods/slabbed/issues/122)) for the report.

### IMPROVED

- The issue-report form asks for a short title, what you did, what happened, and where it happened before you can review a report. Untouched starter text cannot open a draft.
- Review the complete report before opening GitHub. The screen explains that opening a prefilled link sends its text to GitHub before an issue is submitted, and that submitted issues are public.
- Copy the full report text when a report is too long for the 2048-character link limit, then open a blank issue and paste it. Long reports are not silently shortened.

### NEW

- Optionally include client mod IDs and versions in a report. This starts off, reads the list only when selected, and lets you edit entries or remove the entire list before opening GitHub. Logs, local paths, player identifiers, server addresses, world data, resource packs, shaders and settings are not automatically collected.

The glass change was checked with Clean and Clear Glass 26.3.0 on Minecraft 26.3 using regular glass, tinted glass and mixed slab stacks. Automated replacement-model checks cover both game versions. Panes, stained glass and the reporter's full renderer, shader and resource-pack combination remain unverified.

## [0.6.9-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

### FIXED

- Jumping from a bottom slab and placing a block beneath yourself now works once you have cleared the block's lowered body. Placement still refuses a body that overlaps the player or another entity. Thanks to Crownsync ([#120](https://github.com/peetsamods/slabbed/issues/120)) for the report.
- Arrows that land on lowered blocks now rest on the drawn surface and despawn normally, instead of hanging in the air with their despawn timer repeatedly reset. Thanks to bluegamer1166 ([#121](https://github.com/peetsamods/slabbed/issues/121)) for the report and screenshot.

Behavior was checked in-game on Minecraft 26.2 with dispenser-fired arrows on vanilla leaves and stone. The reporter's Soft Leaves setup remains unverified.

## [0.6.6-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

### FIXED

- Lowered blocks keep their drawn height when Fusion replaces or appends block models. Thanks to lilonkish ([#112](https://github.com/peetsamods/slabbed/issues/112)) and EnormeKartoffel ([#116](https://github.com/peetsamods/slabbed/issues/116)) for the reports. Tested with Fusion 1.3.16 on Minecraft 26.2 using a focused resource pack; the reporters' exact packs remain unverified. This does not advertise Fusion support on 26.3, for which no official compatible Fusion build was available.
- Blocks animated by Stupid Block Animations now start at their stored height and rotate around the correct lowered position, avoiding the half-block snap when the animation finishes. Thanks to bluegamer1166 ([#115](https://github.com/peetsamods/slabbed/issues/115)). Tested with Stupid Block Animations 0.1.3 on both game versions.
- The F3 Targeted Block and block-tag readouts follow the lowered block under the crosshair. Thanks to NSSCaptain for the original report on the Fabric 1.20.1 line ([#100](https://github.com/peetsamods/slabbed/issues/100)). The fluid readout is unchanged; this does not change Jade on this game line.

## [0.6.5-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

### NEW

- Report a Slabbed issue from the title screen, pause menu, or alpha notice. Review the Minecraft, Fabric Loader, Slabbed and Fabric API versions before opening a prefilled GitHub draft in your browser. Describe the problem and submit it yourself; submitted issues are public.
- Copy a safe report link if the browser does not open. Reports include only the four reviewed versions, with no logs, mod list, player identifiers, server addresses, chat, local paths or world data.

## [0.6.4-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

- Fix chiseled bookshelves resting on slabs selecting the lower slot when you click an upper slot. Inserting and removing books now follows the slot you aim at. Thanks to [rand0musemame](https://github.com/peetsamods/slabbed/issues/106) for the report.

## [0.6.3-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

For Minecraft 26.2 and 26.3 on Fabric. Requires Fabric API and Java 25.

- Prevent chunk generation from freezing when Lootr initializes a chest minecart during chunk loading. The cart now takes its rail height on its first normal tick. Thanks to [1unarea](https://github.com/peetsamods/slabbed/issues/102) for the report and thread dumps.
- Make block rendering read stable copies of stored heights and placement markers, avoiding reads from chunk data while it is being changed. This addresses the attachment-read race investigated for [#96](https://github.com/peetsamods/slabbed/issues/96), reported by rompeballer; the exact intermittent crash has not been reproduced again, so the report is not yet confirmed resolved.
- Allow trapdoors above fences and walls without treating their invisible entity barrier as occupied building space. Real overlap still blocks placement, and ordinary underside placement remains supported. Thanks to [ch66w](https://github.com/peetsamods/slabbed/issues/98) and [thomashahn42-hash](https://github.com/peetsamods/slabbed/issues/98#issuecomment-6119953750) for the placement reports.

The exact Minecraft 26.2/Lootr combination reported by [iSeoull in #105](https://github.com/peetsamods/slabbed/issues/105) remains unverified. The confirmed chunk-loading reproduction used Minecraft 26.3 with Lootr 1.25.42.124. No blanket resolution of #105 is claimed.

Known validation limits: the full Lithium/Lootr suite is not green. Five redstone checks also fail on the prior release; four other failures are vanilla catalog expectations affected by Lootr. These checks remain outside this patch. Rapid world replacement with queued render jobs remains unproven.

## [0.6.2-alpha+26.2-26.3]

See LAW.md — this changelog does not redefine the law.

One file now covers Minecraft 26.2 and 26.3 on Fabric. Behaviour on 26.3 is unchanged from
0.6.1-alpha; on 26.2 this is the first build with everything the 26.3 line gained since the two
versions split.

- Minecraft 26.2 players get the full 0.6 feature set in this one download: the settings file and
  `/slabdy settings` screen, the two height-nudge key bindings, pistons carrying stored heights,
  minecarts and armor stands seated on lowered blocks, ambient and event particles at the drawn
  height, the lowered-band lighting fix, the rail and redstone work, and every fix listed under the
  26.3 entries below.
- The handful of places where the two game versions differ (the redstone wire and dirt path class
  names, the use-item packet fields, the arm swing after a placement, the Fabric renderer API the
  height-offset model emitter implements, the chain ceiling-support model files) are chosen when the
  game starts; nothing is read per frame.
- Cushions exist only on 26.3, so the cushion seat fix applies there alone.
- Requires Fabric API 0.152.2 or newer on 26.2 and the current Fabric API on 26.3.

## [0.6.1-alpha+26.3]

See LAW.md — this changelog does not redefine the law.

- Fence posts now meet a nearby slab ceiling across a half-block gap. The post keeps its placed height, and its visible connection can be targeted correctly.
- Placing a fitting post beneath a lowered slab now uses the available space correctly.

Release labels now use major.minor.patch plus a maturity label, without numbered alpha or beta counters.

## [0.6.0-alpha.3+26.3] — MC 26.3 alpha

See LAW.md — this changelog does not redefine the law.

### Fixed

- **Rails now slope to meet the rail next to them.** A rail's slope used to come from the grid alone:
  flat, or a full-block ramp toward the rail one cell up. A rail on a lowered block kept that same
  slope, so where a lowered rail met a flush one the two did not line up, and a ramp climbing onto a
  lowered rail was drawn at the full vanilla angle and floated half a block above it. Each straight
  rail now fits its slope to the rail it actually connects to: a lowered rail rises half a block to
  meet a flush neighbour, a ramp onto a lowered rail is only half as steep, and a lowered ramp onto a
  flush rail climbs a block and a half. The rail's outline and targeting box follow the same slope,
  so it can be selected where it is drawn. Each end of a rail answers only to the rail on its own
  side: the lower rail of a pair rises to the higher one, and a rail sitting half a block below both
  of its neighbours becomes a shallow V resting on its block in the middle. Curves are unchanged, a
  ramp's foot never lifts off its block, and a rail is never bent more than a block and a half in
  one cell, so those seams keep the small step vanilla always drew. No stored height moves: only
  the drawn slope between two heights follows the neighbour, the way vanilla's own rail shape
  already does (maintainer ruling, 2026-09-28). A minecart rides the drawn slope too: its height
  follows the rail under it point by point instead of stepping half a block at the cell edge, and
  it tilts along a sloped rail the way it does on a vanilla ramp.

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

- **Minecarts no longer stop dead on the first lowered rail.** A cart crossing onto a rail on a slab
  was dropped half a block the moment its centre entered the cell, and its body then jammed against
  the next rail's full-height support, stopping it even on a powered track. The cart now rides the
  drawn slope down and up, and while the game checks it against blocks it is held at the top of the
  slope, exactly as vanilla does for a cart on a ramp (maintainer ruling, 2026-09-28).

## [0.6.0-alpha.2+26.3] — MC 26.3 alpha hotfix

See LAW.md — this changelog does not redefine the law.

### Fixed

- **Opening newly generated areas that contain paintings or item frames no longer freezes the game.**
  When a chunk finished generating, restoring the decorations saved in it asked for the chunk's blocks
  through a lookup that could wait for the chunk to finish loading, from inside the very load it was
  waiting on, and the server thread stalled for good. Slow terrain generation made it far more likely.
  Restoring a decoration now only uses lookups that answer "not ready yet" instead of waiting, keeps
  any height already saved with it, and otherwise takes its height on a later tick once its area is
  actually there. Decorations from before the remembered-height change, and ones placed by world
  generation, get their height the same way: a one-time migration, never a re-derivation of a saved
  height.

- **Fence and wall posts under top slabs.** Clicking a fence or wall onto the underside of a top slab
  did nothing: the post was asked to hang from the slab's visible underside, half a block up, and a
  post is taller than one block, so it would have poked into the slab and the placement was refused.
  An underside landing is now honored to the physical limit of its cell, stepping back toward grid
  height until the post fits, the same way a side placement already settles onto the real surface
  (maintainer ruling, 2026-09-20). Lanterns, chains and bars, which fit, are unchanged.

## [0.6.0-alpha.1+26.3] — MC 26.3 alpha

See LAW.md — this changelog does not redefine the law.

### Platform

- **Minecraft 26.3.** This line targets the Minecraft 26.3 release on Fabric, carrying every fix
  from the 26.2 `0.6.0` line. Build tooling moved to
  Fabric Loom 1.17 and Gradle 9.5; the mod still needs Java 25 like 26.2. The five chain-under-ceiling
  bridge models use 26.3's new `shade_direction_override` in place of the removed `shade` flag, so
  they look exactly as before. Sodium, Iris, Lithium and Terrain Slabs had no 26.3 builds when this
  line was opened, so it was verified on the vanilla renderer only; those combinations are re-checked
  as the mods ship.

### Changed

- **No more Indium suggestion.** The mod no longer recommends Indium; that mod never existed for
  this Minecraft version and Slabbed has not needed it since it moved to Fabric's own rendering
  API (maintainer ruling, 2026-09-03).

### New

- **Slabbed now has a settings file and a settings screen.** Settings live in `config/slabbed.json`
  and `/slabdy settings` opens a small screen to change them in game. Every setting defaults to
  exactly what the mod did before, so a world that never touches the file behaves as it always has
  (maintainer ruling, 2026-09-06).
- **Flower pots can keep vanilla's gap.** Vanilla leaves a small gap under a flower pot standing on a
  slab; Slabbed normally seats the pot down onto the slab's surface. A new **flower pot seat** setting
  lets builders choose ([#64](https://github.com/peetsamods/slabbed/issues/64)). On *flush* (the
  default) nothing changes. On *vanilla gap*, a newly placed pot keeps the same small gap vanilla would
  leave it, including over a lowered block, where it sits that gap above the surface you can actually
  see rather than floating in the air. Plain flower pots only: decorated pots and candles are
  unaffected. Pots you have already placed never move when you change the setting; it applies to pots
  placed from then on (maintainer ruling, 2026-09-06).
- **Two new key bindings adjust the height of the block you are looking at.** Both start unbound;
  set them in Options > Controls under "Slabbed". One nudges the aimed block half a block down, the
  other back up: down only as far as the real surface beneath it allows, and up only as far as
  flush. The server makes the change and saves it with the world, so it survives a reload and
  everyone on the world sees it. In singleplayer anyone can use them; on a shared world they need
  creative mode or op level 2 (maintainer ruling, 2026-09-06). Blocks that were never placed by a
  player, such as worldgen terrain, `/setblock` scenery, and anything from a world older than the
  saved-height store, carry no recorded height and are refused; break and re-place them to adjust
  them.
- **A warning when your game and the server disagree about block heights.** Slabbed has a
  launch flag that switches back to the pre-0.5 way of working out block heights (see Known
  limitations below). If you join a world whose setting is the opposite of your own, you now get
  one yellow chat message saying which side is out of step, once per connection. Nothing else
  changes; the two sides keep running whatever their own launch settings say
  (maintainer ruling, 2026-09-06).

### Fixes

- **A lowered slab that changes kind in place keeps its height.** A Terrain Slabs grass slab turns
  into a dirt slab when you cover it, the way vanilla grass turns to dirt. On a lowered stack the
  converted slab popped back up to grid height and sank into the block above it, because the change of
  block kind was treated like the slab leaving its cell. A block that changes kind but keeps its shape
  is the same thing you placed, so it now keeps its height (maintainer ruling, 2026-09-13). A change of
  shape, a slab becoming a carpet or a full block becoming a slab, still counts as a new block.
- **Breaking a lowered chest, hopper, lever or rail no longer leaves its height behind.** Slabbed
  remembers the height you placed a block at, and that memory is meant to die with the block. It was
  being cleared through a per-block hook that 28 kinds of vanilla block quietly skip, including
  chests, hoppers, dispensers, furnaces, levers, buttons, pressure plates, rails, repeaters,
  comparators, observers, redstone torches, redstone dust, shulker boxes, lecterns, jukeboxes,
  barrels and decorated pots, so breaking one of those on a lowered spot left the old height sitting
  in the empty cell. Placing a block there yourself always overwrote it, but a block that arrives
  without being placed could inherit the leftover height and sink. The same memory also survived
  `/setblock ... strict`, for every block, and survived a piston head retracting off a lowered cell.
  The clear now happens where the block actually leaves its cell, so it no longer depends on which
  block it was or which command emptied it (maintainer ruling, 2026-09-06). Blocks transformed in
  place, such as grass to dirt, a log being stripped, or copper oxidising, still keep their height,
  as do blocks a piston carries.
- **Minecarts really ride the rail you can see.** A rail laid on a lowered block drew its minecart at
  the right height, but the cart was only painted there: it physically ran half a block above the rail,
  so its hitbox, anything you could hit it with, and anyone riding it were all in the wrong place, and
  only one depth was covered. The cart now sits on the rail where the rail is drawn, keeps that height
  while it runs, when it is saved and reloaded, and when it rolls onto ordinary rails, and rail snapping
  and the tilt on sloped rails follow it (maintainer ruling, 2026-09-06). Carts on ordinary rails are
  unchanged. With the experimental minecart movement enabled the same rule applies, but that path has
  only been checked in automated tests, not in play.
- **Mineshaft minecarts can no longer stall world generation.** When the game builds an abandoned
  mineshaft it creates its chest minecarts on a background thread. Slabbed's rail check for a newly
  placed cart asked the world about the rail from that thread, and such a question is answered by the
  main game thread, which during generation can be waiting on that same background work, so the two
  could wait on each other forever. The check now waits for the cart's first normal tick instead, where
  it already ran anyway. Carts placed by a player are unaffected. Nobody reported this on 26.3; the same
  stall was found and fixed on the Fabric 1.21.1 line, and the guard is carried here before it can happen.
- **Armor stands are no longer refused where they plainly fit.** Placing an armor stand over a lowered
  block checked for room at the old grid height even though the stand ends up standing on the block's
  visible top, so a stand could be turned away by something it was never going to touch, or let into
  space it could not occupy. The check now looks at the band the stand will actually stand in, including
  when you place onto snow or grass growing on a lowered block. Where the stand ends up is unchanged
  (maintainer ruling, 2026-09-06).
- **Pistons no longer flatten what they push.** A block you placed at a lowered height kept that
  height until a piston moved it, after which it sat flat forever, with no way to get the height
  back short of breaking and replacing it. Pushed and pulled blocks now arrive at exactly the height
  they were placed at, sticky pulls and slime chains included; a lowered piston keeps its own height
  through extending and retracting, and its extended head sits at the same height as its base, in
  collision as well as on screen (maintainer ruling, 2026-09-06).
- **Ambient particles spawn at a lowered block's drawn height.** Anything a block puffs out on its
  own — an end rod's sparks, a lit furnace's smoke and flame, an ender chest's swirl, an enchanting
  table's glyphs, mycelium spores, crying obsidian's tears, redstone ore's sparkle, spore blossom
  petals, a wet sponge's drips, a nether portal's haze, fire — used to appear at the block's grid
  cell, floating above a lowered block instead of sitting on it. Every block that emits this way now
  emits from the height it is drawn at, not just the handful that had their own fix before
  (maintainer ruling, 2026-09-06).
- **Placing onto lowered farmland works.** Clicking the visible top of a lowered farmland block to
  plant or build on it could be refused, because the click was checked against the grid cell rather
  than the farmland's drawn top, which sits a sliver below a full block. An exact click on the drawn
  top is now accepted; clicks on the side, below the top, or outside the block are refused as before.
- **Candle and redstone-torch smoke stays with the lowered block.** Snuffing a lowered candle, or a
  lowered redstone torch burning out, puffed its smoke at normal grid height, hovering above the
  block. Both now smoke from the block's drawn height, the way their idle particles already did.
- **Things resting on a lowered block are lit properly.** A cushion, a dropped item, or any small
  creature sitting on the visible top of a lowered full block rendered pitch black, because the game
  took its lighting from the grid cell the thing is in, and that cell still belongs to the block that
  is drawn below it. Anything sitting in the open air above a lowered block is now lit like the open
  air it is visibly in (maintainer ruling, 2026-09-03). Lighting everywhere else is unchanged.
- **Cushions sit on lowered blocks.** 26.3's new cushions are placed onto whatever surface you aim
  at, but placing one on a lowered block was silently refused: the game checked the block's grid cell,
  which the cushion overlaps, and concluded the cushion was buried inside stone even though the stone is
  drawn below it. A block now only counts as burying a cushion where its drawn body actually overlaps
  it, so a cushion aimed at a lowered block's visible top lands there and stays (maintainer ruling,
  2026-09-03). Cushions on ordinary blocks are unchanged.
- **Tilling and shovelling keep a lowered block lowered.** Turning a lowered dirt block into farmland
  with a hoe, or a lowered grass block into a dirt path with a shovel, used to drop the block back to
  normal height, because the freshly transformed block is a sliver shorter than a full cube and the
  height-lock treated it like a brand-new kind of block. The block you placed is still there, only
  transformed, so it now stays exactly where you put it (maintainer ruling, 2026-09-03). Any in-place
  transform whose result still fills the cell (at least 15/16 tall) keeps its height; slabs, carpets
  and other partial replacements still clear it as before.
- **Scaffolding on a lowered column is stood on at its real height.** Scaffolding has no solid body;
  its only collision is a thin standing layer that Minecraft switches on when your feet are above
  the top of the block. That check compared your feet with the unlowered block, so on scaffolding
  placed on a slab the layer never appeared: you climbed to the top, then sank and slid back down
  as soon as you released jump. The check now uses the lowered height, so you stand where the
  scaffolding is drawn. Scaffolding on plain ground is unchanged
  ([#65](https://github.com/peetsamods/slabbed/issues/65)).
- **Starts alongside Lithium.** With Lithium installed, the game crashed on startup before the
  title screen, because both mods rewrite the same piece of Minecraft's explosion code. It now
  starts, and explosions behind a lowered block follow normal Minecraft rules while Lithium is
  present (Lithium's optimised explosion path stays in charge there). Arrows and snowballs still
  hit a lowered block where it is drawn, and mobs still cannot see through it, with Lithium
  installed. ([#74](https://github.com/peetsamods/slabbed/issues/74))
- **Lowered blocks stay solid with Lithium installed.** Lithium swaps in its own, faster search
  for the blocks an entity can bump into, and that search never saw the part of a lowered block
  that hangs below its grid cell, so with Lithium you could walk through the lower half of what
  you can see. Slabbed now adds that hanging part to Lithium's search as well (only after checking
  that Lithium's search is present and still looks the way this build was tested against; a future
  Lithium that changes it gets a warning in the log instead of a crash).
  One narrow edge stays open: a lowered block hanging into a 16×16×16 chunk section that is
  otherwise completely empty is still missed by Lithium's search, which skips empty sections
  outright.
- **Dirt paths and farmland convert to dirt under your placements.** Placing a block on a dirt
  path or farmland now converts the trampled block to dirt first, the same way vanilla does
  under solid full blocks — so the placed piece sits on a real full surface instead of a
  1/16-sunken sliver the height bookkeeping reads dishonestly. Planting is safe: a crop that
  NEEDS the farmland (seeds) converts nothing and plants normally, and a conversion whose
  placement fails afterwards is rolled back exactly (maintainer ruling, 2026-09-01).
- **Side placements are exact at every depth.** Clicking the visible side face of a deeply
  lowered block already landed the new piece at the aimed height, but the placement's internal
  bookkeeping disagreed with itself past half a block: a deep landing over solid ground was
  stamped "flat" while its exact height said otherwise, and a deep slab fed neighbours a
  half-block floor instead of its real depth. The bookkeeping now follows the aimed face
  (maintainer ruling, 2026-09-01: WYSIWYG is absolute). Where the aim would bury the piece in
  solid ground, the placement now seats on the real surface — aim is honored to the physical
  limit, never past it, and the stored height agrees with what you see (maintainer ruling,
  2026-09-02: the burial arbitration resolves to the real seat).
- **Paintings hang where you see the block, and hung things remember it.** A painting placed on a
  lowered block's visible face hung at normal grid height, floating above the surface it was aimed at;
  it now hangs on the drawn face like item frames do. And both frames and paintings now remember the
  height of the face they were hung on: it is decided once, when you hang them, saved with the world,
  and never re-read from the wall. Rebuilding the wall behind a frame at a different height moves the
  wall, not the frame (maintainer ruling, 2026-09-13: where you place it is where it stays applies to
  everything hung on a wall). Frames from an older save take their height from their wall once, the
  first time they load, and remember it from then on.
- **Item frames hang where you see the block.** An item frame placed on a lowered block's
  visible face hung at normal grid height, floating above (or beside) the surface it was
  aimed at. Frames — glow frames included — now hang on the support's drawn face (maintainer
  ruling, 2026-09-01). Under the hood only the frame's clickable box and its drawing move;
  the frame's real position stays on the grid so support checks keep judging the right block.
- **Campfire smoke rises from the fire, not above it.** A lowered campfire's crackle, smoke
  column, and cooking smoke all spawned at normal grid height, hovering in the air above the
  visible fire. All three now emit from the campfire's drawn height (maintainer ruling,
  2026-09-01).
- **Chains follow a lowered beam.** A chain hanging under an ordinary lowered block (a cantilevered
  beam, for instance — not a slab) stayed at grid height while the lantern on the same chain
  correctly followed the beam down, so the beam's lowered body visually sank into the chain's top
  segment. The chain now follows its cap exactly, and everything hanging from the chain agrees with
  it (maintainer ruling, 2026-09-01). Chains under top/double slabs are untouched — they keep their
  dedicated flush bridge rendering.

### Known limitations

Three blanket caveats up front:

- **A world built on a version before 0.5 shows its previously lowered blocks flat.** A block's
  height is decided and locked in the moment you place it, but only going forward: a block placed
  under an earlier version has no such record, and this build does not recompute its height from its
  neighbours the way older versions did. The block itself is not moved or damaged, and everything you
  place from now on lowers and locks in correctly; it is specifically already-placed lowered blocks
  that render and behave as if they were never lowered. There is no automatic conversion, the new
  height keys cannot adjust a block with no record (break and re-place it instead), and the same
  applies to lowered-looking blocks from world generation, `/setblock`, or another mod. The launch
  flag described below is the only way back to the old behaviour, and it has costs of its own.
  **Back up any world before opening it in this build**, and consider a copy or a fresh world first.
- **Broad mod compatibility is an unverified alpha risk.** Running this build inside large modpacks
  has not been broadly tested, and Sodium, Iris, Lithium and Terrain Slabs had no 26.3 builds when
  this line was opened, so it has only been checked on the vanilla renderer (see Platform above).
- **No formal performance benchmark was run.** Normal play has felt smooth, but nothing here is a
  measured performance guarantee; please treat it as an open question and report anything that feels
  off.

Everything under New and Fixes above passes its automated tests. The following have **not yet been
re-verified in live play on 26.3** and should be treated as "being verified", not "done":

- The settings screen and the flower-pot seat option in both of its modes.
- The two height-nudge key bindings end to end (the Controls rows, the nudge itself, the on-screen
  reply).
- A block keeping its lowered height through a piston push or pull, drawn exactly once.
- Minecarts riding a lowered rail, and armor stands placed on a lowered surface.
- Ambient and event particles (candles, torches, levers, redstone wire, campfires, end rods,
  furnaces, ender chests) at a lowered block's drawn height.
- Placing onto lowered farmland at every depth.
- The yellow chat warning when your game and the server disagree about the height flag.
- Breaking a lowered chest, lever or rail leaving no height behind in the empty cell, and a block a
  piston later pushes into that cell arriving flush.
- Standing on a scaffolding column placed on a slab without sinking back down.

Known open issues, carried from the 26.2 line and unchanged here:

- In some deep arrangements, a hanging chain can still render at the wrong height even though its
  targeting outline and collision are correct.
- A connected dripstone's second segment at depth may still misbehave; this is parked for a
  follow-up build.
- In certain deep arrangements, a few block families (doors, carpets, banners, and beds) may still
  land at grid height rather than the lowered height; powder snow intentionally never lowers.
  Per-family placement height is ongoing work.
- Redstone dust carries a signal up a lowered step but not back down it. This looks like an existing
  vanilla quirk made more visible by lowered blocks rather than something the mod does, but it has
  not been fully root-caused, and a fix applied before it is properly diagnosed risks breaking dust
  connections that currently work, so it is deferred rather than rushed.

- **The `-Dslabbed.frozenDy=false` launch flag is an escape hatch for worlds built before 0.5, not
  a setting to toggle casually.** With it set, the mod goes back to recomputing a block's height
  from its neighbours every time, the way it worked before 0.5.0, and it ignores the height a
  block was locked in at when it was placed. Three consequences follow. It does not restore builds
  that already look flat after upgrading; the old recompute simply resumes, and it may land
  differently than it originally did. Turning it back on later does not undo anything either; the
  mod just resumes trusting locked-in heights. And in multiplayer your game and the server must
  have the same setting, because otherwise the heights your game draws and the heights the server
  places you against can disagree, so a block can look like it is somewhere you cannot stand, or
  the reverse. The mod does not fix a mismatch for you; when you see the new chat warning, ask
  whoever controls the side that is out of step, usually the server's launch flags, to match the
  other side (maintainer ruling, 2026-09-06).

**How you can help.** If you hit a problem, the most useful report includes:

- **Reproducible steps**: what you placed, where, and in what order, so it can be recreated.
- **Your full mod list** and loader version, plus the line `/slabdy build` prints, which names the
  exact build you are running.
- **Your `latest.log`, or the crash report** where one was produced.
- **A screenshot or video** of the problem.
- **For performance reports:** the same scene with Slabbed enabled versus disabled. "Lag with the
  mod on and off" versus "lag only with the mod on" is worth ten times a bare "it lags".

Thank you for testing an alpha; every report above makes the next build better.

## [0.5.2-alpha.10+26.2] — MC 26.2 alpha hotfix

See LAW.md — this changelog does not redefine the law.

Version note: alpha.8 and alpha.9 are held by the Fabric 1.21.1 line (shared alpha series), so this
hotfix takes the next free number.

### Fixes

- **Scaffolding on a lowered column is stood on at its real height.** Scaffolding has no solid body;
  its only collision is a thin standing layer that Minecraft switches on when your feet are above
  the top of the block. That check compared your feet with the unlowered block, so on scaffolding
  placed on a slab the layer never appeared: you climbed to the top, then sank and slid back down
  as soon as you released jump. The check now uses the lowered height, so you stand where the
  scaffolding is drawn. Scaffolding on plain ground is unchanged.

## [0.5.2-alpha.7+26.2] — MC 26.2 alpha hotfix

See LAW.md — this changelog does not redefine the law.

### Fixes

- **Starts alongside Lithium.** With Lithium installed, the game crashed on startup before the
  title screen, because both mods rewrite the same piece of Minecraft's explosion code. It now
  starts, and explosions behind a lowered block follow normal Minecraft rules while Lithium is
  present (Lithium's optimised explosion path stays in charge there). Arrows and snowballs still
  hit a lowered block where it is drawn, and mobs still cannot see through it, with Lithium
  installed. ([#74](https://github.com/peetsamods/slabbed/issues/74))
- **Lowered blocks stay solid with Lithium installed.** Lithium swaps in its own, faster search
  for the blocks an entity can bump into, and that search never saw the part of a lowered block
  that hangs below its grid cell, so with Lithium you could walk through the lower half of what
  you can see. Slabbed now adds that hanging part to Lithium's search as well (only after checking
  that Lithium's search is present and still looks the way this build was tested against; a future
  Lithium that changes it gets a warning in the log instead of a crash).
  One narrow edge stays open: a lowered block hanging into a 16×16×16 chunk section that is
  otherwise completely empty is still missed by Lithium's search, which skips empty sections
  outright.

## [0.5.2-alpha.6+26.2] — MC 26.2 alpha hotfix

See LAW.md — this changelog does not redefine the law.

### Fixes

- **Chains follow a lowered beam.** A chain hanging under an ordinary lowered block (a cantilevered
  beam, for instance — not a slab) stayed at grid height while the lantern on the same chain
  correctly followed the beam down, so the beam's lowered body visually sank into the chain's top
  segment. The chain now follows its cap exactly, and everything hanging from the chain agrees with
  it (maintainer ruling, 2026-09-01). Chains under top/double slabs are untouched — they keep their
  dedicated flush bridge rendering.

## [0.5.2-alpha.1+26.2] — MC 26.2 alpha

Released 2026-08-31 under the source tag `release/mc262-0.5.2-alpha.1`, published to Modrinth.

See LAW.md — this changelog does not redefine the law.

### Changed

- **Dev-only flag rename.** Three developer diagnostic flags lost their old personal-name prefix
  and are now `-Dslabbed.beta4AboveAngleRedOnly`, `-Dslabbed.beta4AdjacentVisibleRedOnly`, and
  `-Dslabbed.beta4TargetingRedOnly`; the diagnostic log markers they gate were renamed the same
  way (`SLABBED_BETA4_*` / `SLABBED_BETA35_*`). These are development tools that are off by
  default and not part of any released feature; the rename only matters if you had one of the old
  flags in a launcher profile — swap the old prefix for `slabbed.` and keep the rest.

### New

- **Terrain Slabs slabs you place now act like their vanilla counterparts.** A grass slab, dirt
  slab, or any other Terrain Slabs slab that a player places gets the same locked-in height as a
  vanilla slab: it lowers onto lowered supports, cantilevers at the matching height, stacks, and is
  no longer silently refused when aimed below half a block down. This lifts the limitation
  documented in the 0.5.0-alpha.1 notes ("TS-on-vanilla, TS+TS, deep chains"). Natural Terrain
  Slabs terrain generated by the world is deliberately untouched — it never receives a placed
  height and keeps rendering exactly as Terrain Slabs made it, which is what protects terrain from
  see-through seams. Objects sitting on natural Terrain Slabs terrain are a separate follow-up.
  Verified by automated tests and confirmed in live play.

### Fixes

- **Mobs, arrows, and explosions respect what you see.** A block resting lower than its grid cell
  was invisible to sight lines and projectiles in its lower half — mobs could see (and shoot) you
  through visibly solid cover, arrows flew through the drawn body, and an explosion behind it
  sheltered nobody. All three now treat a lowered block as solid exactly where it is drawn. The
  empty-looking space above it is correctly clear to all three as well.
- **Lowered blocks are solid exactly where you see them.** A block resting lower than its grid cell
  was solid for half a block *above* its visible top: you stood in the air above the surface instead
  of on it, and you could not step up onto it from an adjacent slab at all — the invisible ledge was
  taller than you can jump. The block's collision now follows its visual, so the surface you see is
  the surface you stand on. The underside is unchanged, so nothing has become walk-through-able.
  ([#31](https://github.com/peetsamods/slabbed/issues/31))
- **Scaffolding stacks where you aim again.** Side-clicking a scaffolding column to extend it did
  nothing; clicking its top face put a floating scaffolding diagonally away from where you aimed, and
  those strays stayed behind when the original was broken. Vanilla moves a scaffolding placement away
  from the cell you clicked, and the mod was measuring the height against the clicked cell instead of
  the one the block actually landed in, then freezing that wrong height permanently.
  ([#65](https://github.com/peetsamods/slabbed/issues/65))
- **Deep scaffolding accepts side-clicks.** Side-clicking a scaffolding column that renders a block
  or more below its cell no longer makes the block flicker in and vanish — the server now validates
  the click against the position you can actually see. Confirmed in live play.
- **Things hang under lowered lanterns.** Hanging a chain (or anything) beneath a lantern that sits
  lower than its cell no longer gets silently refused. Confirmed in live play.

### Improved

- **The debug commands actually exist now.** `/slabdy` and `/slabdev` are meant to ship in every
  build, switched off until you ask for them. On this build neither one was reachable at all:
  `/slabdev` only registered from a development-only companion that is not in the download, and
  `/slabdy` had never been registered anywhere. Both are now available in the released build, off
  by default, and neither does anything until you type it. `/slabdy row` prints the full
  diagnostic readout for the block you are looking at, and `/slabdy build` (or `/slabdev build`)
  prints the exact build you are running, which is what a bug report needs. `/slabdev debug` and
  `/slabdev record` keep their existing spelling; in a normal download they answer "not available
  in this build" instead of failing silently, because the overlay and the recorder they drive are
  development tools that are deliberately not shipped. The `/slabrig` test-scene commands stay out
  of the download, unchanged.

## [0.5.0-alpha.1+26.2] — MC 26.2 alpha

**A heads-up before you update**

This alpha finally locks in a block's height the moment you place it — no more slow pop-in, no more things drifting or flickering after you've already built them. It's the biggest fix I've made since I started this mod back in February, and it's the reason this build is worth trying.

The tradeoff: that locked-in height only starts existing for blocks placed *under this version*. If you open a world you built on an earlier version, anything you'd already lowered won't carry that forward — it'll look like it was placed at normal height instead. Nothing is deleted or broken, it's a visual/behavior reset for blocks placed before this update, not data loss.

**Please back up any world you care about before opening it in this build.** If you want your existing world to stay exactly as it is for now, just hold off and keep playing on your current version — try this one on a copy, or a fresh world, first.

I'm looking into fixing this for existing worlds automatically in a follow-up build. In the meantime, if you're comfortable editing your launcher's JVM arguments, adding `-Dslabbed.frozenDy=false` restores the old behavior.

This is an alpha because I want real feedback before I call anything stable — if something looks wrong, tell me. Thanks for testing.

Full details for everything below are in "Known limitations and alpha testing request."

### New

- **Your block stays where you put it.** A placed block's height is now decided at the moment you place it and locked in from then on. Nothing that happens nearby afterwards — breaking a neighbor, placing next to it, updates rippling through the area — will ever move a block you already placed. This is the headline change of this build, it is on by default, and it has been confirmed in live play, including specifically testing that removing a lowered block's own support does not pop a block placed on top of it. **This does change how existing worlds look — read the first item under Known limitations before you open one.**
- **Build deeper.** Stepped-down slab arrangements are no longer stopped at one full block below grid level; towers can now keep lowering past the old limit. Confirmed in live play down to two and a half blocks below, including a crash-free deep-tower stress pass.
- **World-join notice.** Joining a world now shows a short notice reminding you that you are on a pre-release build, and its dismiss option now reports honestly instead of claiming success when it could not apply.

### Improved

- **Blocks land where you aim.** The landing logic for slabs and full blocks was rebuilt so that the spot you aim at is the spot you get, and side placements deep below grid level are no longer rejected by the server. Confirmed in live play.
- **Chains and dripstone under lowered ceilings.** Continuing a chain or dripstone run from a lowered slab behaves much better: new links line up with the existing run instead of drifting, a chain placed against a flush ceiling no longer ends up half a block too high, follow-on links well below the surface are accepted, side-aimed placements pick the correct half, and dripstone continues correctly both upward and downward — including when you click its side. Confirmed much improved in live play; a few scenarios, including chains placed against a flush ceiling and the deepest runs, are still being verified (see Known limitations).
- **Clicking into visible space works.** When a block renders below floor level, clicking its top face now places into the open space you can actually see instead of refusing the click. Confirmed in live play.
- **A wave of ported stability fixes.** The stability campaign from the 1.21.11 line is now in this build: torches, fences, walls, and bottom slabs sit correctly on lowered top-slab carriers; vertical slabs keep their anchoring and never pop; and Terrain Slabs blocks are never mistaken for Slabbed carriers, with the overhang traversal logic guarded accordingly. Confirmed together in a live session.
- **Terrain Slabs compatibility.** Deferring to Terrain Slabs' own "on-top" blocks now covers everything Terrain Slabs treats that way, not just vegetation. Verified by automated tests.
- **Placement-state hardening.** A broad defensive pass tightened how placement-time state is captured and preserved — height read-back, waterlogging symmetry, freeze handling for connecting blocks, marker hand-off, and more. To be clear about credit: the day-to-day stability you will feel comes chiefly from the locked-in placement height described under New; this pass hardens the same placement-time data that feature relies on.
- **Leaner world sync.** The data that carries placed-height information in chunk sync is now compacted. Verified by automated tests. (This is the same change that fixes the chunk-loading failure below.)
- **Cleaner release jar.** Development-only diagnostics are now separated out of the normal release jar.

### Fixes

- **Worlds no longer fail to load after dense slab building** *(reported as issue #38)*. A chunk holding enough placed slabs could exceed a size limit and refuse to load, taking that part of the world with it. The placed-height data is now stored compactly so it stays well under the limit. Verified by automated tests.
- **Mobs no longer spawn on bottom slabs** *(reported as issue #39)*. Slab mob-proofing behaves like vanilla again. Verified by automated tests; a long overnight spawn check has not been run.
- **A significant rendering slowdown is fixed.** Reading a block's locked-in height on the render path no longer takes a shared lock or allocates memory for every block in view, and rendering blocks near a lowered surface no longer routes through reflection. Confirmed smooth in live play across ordinary building, chunk loading, and a dense build; no formal benchmark comparison was run, so please still report performance issues per the request below.
- **Standing signs of every wood now sit flush on a lowered slab.** Previously only oak did; every other wood's standing sign could float above the surface instead of resting on it.
- **Overlap protection.** Placements that would interpenetrate a lowered block already occupying that space are now refused — including the case of placing through an open trapdoor — while legitimate edge-contact placements still work. Confirmed in live play.
- **Hoppers and chests no longer snap.** Hoppers, chests, and similar flat block entities hold their placed height instead of snapping to grid. Confirmed in live play.
- **Stale visuals refresh promptly.** The rendered shape of blocks near a height change now updates right away instead of showing an outdated shape — including with Sodium, where the correction could previously take up to about 30 seconds — and fences, walls, and iron bars connect visually without delay. (The blocks themselves never moved; this fixes the picture catching up to reality.) Verified in live sessions.
- **Particles sit at the right height.** Lowered candles, candle cakes, brewing stands, wall redstone torches, and decorated-pot insert bursts now spawn their particles at the lowered model instead of half a block above it (the remaining particle fixes ported from the 1.21.11 line).
- **Copper chain texture.** A bridged copper chain under a slab ceiling no longer renders with the plain iron chain texture. Confirmed in live play.

### Known limitations and alpha testing request

Three blanket caveats up front:

- **If you open a world you built on an earlier version, its previously lowered blocks will look flat.** Height is now decided and locked in the moment you place a block, but only going forward — a block placed under an earlier version has no such record, and this build does not fall back to recomputing its height live the way older versions did. The block itself is not moved or damaged, and anything you place from now on will lower and lock in correctly; it is specifically already-placed lowered blocks that will render and behave as if they were never lowered. There is no automatic conversion for existing worlds, and this also applies to lowered-looking blocks from world generation, `/setblock`, or another mod. **Back up any world before opening it in this build**, and consider testing on a copy or a fresh world first.
- **Broad mod compatibility is an unverified alpha risk.** Running this build inside large modpacks has not been broadly tested.
- **No formal performance benchmark was run.** A significant render-path slowdown was found and fixed this build (see Fixes), and normal play has felt smooth since, but nothing here is a measured performance guarantee — please treat it as an open question and report anything that feels off.

The following changes shipped in this build pass their automated tests but have **not yet been fully re-verified in live play**. They should be improvements — please treat them as "being verified," not "done," and report anything odd:

- Client and server agreeing on placement height at the instant of placement (this targets the brief flicker some placements showed).
- Ordinary objects such as flower pots landing at the aimed height.
- Interacting with deeply lowered blocks — empty-hand use, use while holding an item, and powder-snow contact — no longer being rejected by the server.
- Deep placements being validated against the actual slab shapes rather than a coarse approximation.
- Potted-plant changes (for example, planting into an empty pot) keeping the pot's placed height.
- Lever, powered redstone wire, and use-created fire particles seating at the lowered height.
- Chains placed against a flush ceiling landing at the corrected height, and the deepest chain and dripstone continuation cases (runs continuing well past one block down).

Known open issues:

- In some deep arrangements, a hanging chain can still render at the wrong height even though its targeting outline and collision are correct.
- A connected dripstone's second segment at depth may still misbehave; this is parked for a follow-up build.
- In certain deep arrangements, a few block families — doors, carpets, banners, and beds — may still land at grid height rather than the lowered height (powder snow intentionally never lowers). Per-family placement height is ongoing work.
- Redstone dust carries a signal up a lowered step but not back down it. This looks like an existing vanilla quirk made more visible by the mod's lowered blocks rather than something the mod itself is doing, but it has not been fully root-caused — and a fix applied before it is properly diagnosed risks breaking dust connections that currently work correctly, so it is deferred rather than rushed.

**How you can help — alpha testing request.** If you hit a problem, the most useful report includes:

- **Reproducible steps** — what you placed, where, and in what order, so we can recreate it.
- **Your full mod list** (and loader version).
- **Your `latest.log`, or the crash report** where one was produced.
- **A screenshot or video** of the problem.
- **For performance reports:** a comparison of the same scene with Slabbed enabled versus disabled — a report that says "lag with the mod on AND off" versus "lag only with the mod on" is worth ten times a bare "it lags."

If we need extra detail on a specific report, we may send you a separate diagnostics build to reproduce it with — the normal release jar you have now carries none of that tooling.

Thank you for testing an alpha — every report above makes the next build better.

## [0.4.2-beta.2+26.2] - MC 26.2 debug HUD release correction

- Fixed an unintended player-facing debug HUD: the `[slabdy]` target-dy overlay now defaults off in normal builds.
- Added an explicit client command for diagnostics: `/slabdev debug on`, `/slabdev debug off`, and `/slabdev debug toggle`.
- The JVM opt-in `-Dslabbed.targetDyOverlay=true` still enables the overlay for dev/test runs.

## [0.4.2-beta.1+26.2] — MC 26.2 port

Forward-port of the 26.1.2 build to Minecraft 26.2, plus a crosshair-targeting overhaul.

### Improvements over the 1.21.1 / 1.21.11 releases
This is the **first shipped Slabbed build on any Minecraft version to use the offset-aware targeting
overhaul.** The 1.21.1 and 1.21.11 releases (and the 26.1.2 base) still run the legacy ~3k-line post-hoc
retargeter, which only repaired targeting *after* vanilla's raycast and broke WYSIWYG while holding a slab.
26.2 replaces that whole approach with `SlabbedOffsetRaycast` (details below), so crosshair, outline, HUD,
pick owner, and placement face agree by construction — a meaningful correctness + maintainability step the
other versions have not yet received. The opposite-side compound placement fix is likewise new here.

### Fixed + LIVE-CONFIRMED
- **Crosshair targeting overhaul.** Replaced the legacy post-hoc retarget (a ~3k-line pass that rewrote the
  hit *after* vanilla's raycast and broke only while holding a slab — displaced outlines, `target: none`,
  wrong-block selection) with `SlabbedOffsetRaycast`: an offset-aware *nearest-hit* block raycast installed
  via a single redirect on the block-pick call. The crosshair, selection outline, `[slabdy]` HUD, pick owner,
  and placement face now agree (WYSIWYG). Gated by `-Dslabbed.offsetRaycast=false` (restores the legacy lanes).
- **Opposite-side slab placement on −1.0 compounds.** Clicking the side face of a compound column no longer
  places the slab on the *opposite* side; the legacy "visible-lane" guard that flipped placement (a workaround
  for the old broken targeting) is now confined to the legacy regime.
- **Slab-friendly stairs.** Stairs sitting on lowered slab-supported surfaces keep their step collision
  aligned with the lowered visual body (was colliding at the vanilla grid height).
- **Slab-friendly scaffolding.** Lowered scaffolding can be climbed and passed through at the slab-adjusted
  visual height.

### Known issues (deferred to a future version)
- **On-top placement flicker.** A slab placed on top of a deeply-lowered (−1.0) stack briefly renders one
  step lower before settling at its final (server-authoritative) height — a one-tick client-prediction flicker.
  The final placement is correct and consistent; only the placement instant flickers.
- **Gaps on deep mixed-offset stacks.** Per-block lowering can leave half-/full-cell gaps where pieces at
  different offsets (−0.5 vs −1.0) meet, since the model doesn't yet tile mixed offsets into a seamless
  surface. Same family as the deferred **slab-combining** feature; planned next focus.

### Test / process
- Headless gametest net at **136 checks** (incl. honest-band placement against −1.0 compounds, compound
  side-placement clicked-side, cantilever-against-cantilever, dy fingerprint). Targeting correctness is a
  live/recorder-verified concern (the client raycast can't be asserted server-side).

## [0.4.1-beta.1+26.1.2-port] — MC 26.1.2 port

Version reconciliation: this 26.1.2 port branched from the `0.2.0-beta` line and was never renumbered, so
its `mod_version` lagged at `0.2.0-beta.4+26.1.2-port` even though it carries the full `0.4.0`-era content
(the forward-ported June fix families, Terrain Slabs compat, and the WYSIWYG placement fixes). Bumped to
`0.4.1-beta.1+26.1.2-port` to join the `0.4.x` line the 1.21.1 / 1.21.11 builds shipped under.

### Content already in this port (carried forward; not new in this bump)
- Terrain Slabs compat: render-region crash guard, world-hole fix, dual mod-id gate, P0.4 object lowering.
- Connecting blocks break-across-step (fence / wall / pane); ceiling-hung dy-from-above; NEVER-POP freeze.
- WYSIWYG placement: RC1 + RC2 (+ GAP-1/2), live bug fixes A/B/C/D.

### Fixed + LIVE-CONFIRMED (2026-06-19)
- **WYSIWYG side-click follow:** a slab placed by clicking a lowered block's SIDE face now follows to that
  lowered surface (lands where the crosshair clicked) instead of freezing flat 0.5 above; clicking the flat
  ground beside a lowered block still stays flat (NEVER-POP rail intact).
- **Redstone torch particle** follows the lowered model (new `RedstoneTorchParticleMixin` — RedstoneTorchBlock
  has its own animateTick the regular torch mixin didn't cover).
- **Vegetation flush on Terrain Slabs:** double-tall plants no longer split (upper half was lowering −0.5 via
  an un-TS-gated `isBottomSlab`); both halves now flush on TS, unchanged on vanilla slabs.

### Test / process
- Standardized **Release Sanity Checklist** + a dy **FINGERPRINT** regression suite (`dy-baseline.txt`).
- Headless gametest net = **107 checks** (resting dy, connectors, survival, real `useOn` placement, collision
  presence, compound chain matrix, vegetation). RC3 dy RED-verified DONE headlessly. Caught + fixed a
  false-green (tall plants despawn on a bare slab — the test was measuring air).
- ~28 KB dev diagnostic recorders removed from the release jar. Tier-2 client dy dump (dev-only, jar-excluded).
  `./gradlew25` Java-25 wrapper.

### Deferred (post-release, by design — NOT pre-release blockers)
- **Full VS+TS slab combining.** Vanilla-slab-on-TS already merges into a full block ("mixed slab", P0.4); a
  *TS* slab itself lowering/combining (TS-on-vanilla, TS+TS, deep chains) is deferred — TS blocks are
  categorically `shouldSkipOffset` to protect TS terrain rendering (the world-hole guard); relaxing it is a
  scoped post-release feature needing heavy live terrain testing.
- **Step-up onto a lowered slab** feels different from a vanilla slab — collision intentionally stays at
  vanilla cell height so you can't clip through lowered blocks. Known minor quirk.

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
Special thanks to Steve (@steve6472) for the extensive PR investigation into hitbox selection, ghost rendering, slab placement edge cases, and bounded slabbed-depth behavior. The PR was not merged directly, but it helped shape the Beta 4 compound-lane decisions and release guardrails. PR: https://github.com/joolbits/slabbed/pull/8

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
