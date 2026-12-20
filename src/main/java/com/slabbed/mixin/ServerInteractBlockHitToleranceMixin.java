package com.slabbed.mixin;

import com.slabbed.compat.UseItemOnPacketAccess;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.network.PersonalPlacementPayload;
import com.slabbed.network.PlacementDyCorrectionServer;
import com.slabbed.placement.LandingHitValidationPolicy;
import com.slabbed.util.SlabbedDiagnosticsBridge;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import com.slabbed.compat.PlayerSwing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerInteractBlockHitToleranceMixin implements PersonalPlacementPayload.ConnectionState {
    @Unique private boolean slabbed$personalVanillaPlacement;

    @Override
    public boolean slabbed$vanillaPlacement() {
        return slabbed$personalVanillaPlacement;
    }

    @Override
    public void slabbed$setVanillaPlacement(boolean vanilla) {
        slabbed$personalVanillaPlacement = vanilla;
    }

    private static final double EPSILON = 1.0e-6d;
    private static final String REPEAT_SEAM_TRACE_OPT_IN = "slabbed.beta4RepeatMergeTrace";

    @Shadow @Final public ServerPlayer player;

    /**
     * Carries only the current handler argument to the post-reschedule ack seam. It is not an armed
     * correction scope: the off-thread pass clears it when vanilla reschedules by throwing.
     */
    private static final ThreadLocal<ServerboundUseItemOnPacket> SLABBED_C3_PACKET = new ThreadLocal<>();

    @WrapMethod(method = "handleUseItemOn")
    private void slabbed$c3FinalizeAuthorCorrection(
            ServerboundUseItemOnPacket packet,
            Operation<Void> original
    ) {
        ServerLevel world = player == null ? null : player.level();
        boolean authoritativePass = world != null
                && world.getServer() != null
                && world.getServer().isSameThread();
        ServerUseSnapshot recorderBefore = authoritativePass && SlabbedDiagnosticsBridge.enabled()
                ? slabbed$captureUseSnapshot(world, packet)
                : null;
        SlabbedDiagnosticsBridge.PacketScope recorderScope =
                recorderBefore == null
                        ? null
                        : SlabbedDiagnosticsBridge.openUsePacketScope(
                                "server",
                                UseItemOnPacketAccess.sequence(packet),
                                player.getUUID().toString(),
                                world.dimension().identifier().toString());
        boolean handlerReturned = false;
        SLABBED_C3_PACKET.set(packet);
        try {
            original.call(packet);
            handlerReturned = true;
            PlacementDyCorrectionServer.finishNormalReturn();
        } finally {
            if (recorderScope != null) {
                try {
                    if (!recorderScope.claimed()) {
                        slabbed$recordGenericServerUse(
                                world, packet, recorderBefore, handlerReturned);
                    }
                } finally {
                    recorderScope.close();
                }
            }
            PlacementDyCorrectionServer.clearScope();
            SLABBED_C3_PACKET.remove();
        }
    }

    private ServerUseSnapshot slabbed$captureUseSnapshot(
            ServerLevel world,
            ServerboundUseItemOnPacket packet) {
        BlockHitResult hit = packet == null ? null : UseItemOnPacketAccess.hitResult(packet);
        if (hit == null) {
            return null;
        }
        BlockPos target = hit.getBlockPos();
        BlockState state = world.getBlockState(target);
        ItemStack heldStack = player.getItemInHand(UseItemOnPacketAccess.hand(packet));
        return new ServerUseSnapshot(
                state,
                SlabSupport.getYOffset(world, target, state),
                SlabAnchorAttachment.storedPlacementDy(world, target),
                heldStack == null || heldStack.isEmpty()
                        ? "empty"
                        : BuiltInRegistries.ITEM.getKey(heldStack.getItem()).toString());
    }

    private void slabbed$recordGenericServerUse(
            ServerLevel world,
            ServerboundUseItemOnPacket packet,
            ServerUseSnapshot before,
            boolean handlerReturned) {
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        BlockPos target = hit.getBlockPos();
        BlockState afterState = world.getBlockState(target);
        double afterDy = SlabSupport.getYOffset(world, target, afterState);
        double afterStoredDy = SlabAnchorAttachment.storedPlacementDy(world, target);
        LinkedHashMap<String, String> row = new LinkedHashMap<>();
        row.put("actionType", "use_block");
        row.put("heldItem", before.heldItem());
        row.put("clickedOwnerPos", target.toShortString());
        row.put("clickedFace", hit.getDirection().getSerializedName());
        row.put("clickedHitVec", slabbed$recorderVec(hit.getLocation()));
        row.put("placementPos", "none");
        row.put("beforeState", before.state().toString());
        row.put("beforeDy", slabbed$recorderDy(before.dy()));
        row.put("beforeStoredDy", slabbed$recorderDy(before.storedDy()));
        row.put("afterState", afterState.toString());
        row.put("afterDy", slabbed$recorderDy(afterDy));
        row.put("afterStoredDy", slabbed$recorderDy(afterStoredDy));
        row.put("actualResult", "unknown");
        row.put("validationDecision", "unknown_at_handler_boundary");
        row.put("handlerDecision", handlerReturned ? "returned" : "threw");
        row.put("functionalOutcome",
                before.state().equals(afterState)
                        ? "no_target_state_change_observed"
                        : "target_state_changed");
        SlabbedDiagnosticsBridge.recordAction(row);
    }

    private static String slabbed$recorderDy(double dy) {
        return Double.isFinite(dy) ? String.format(java.util.Locale.ROOT, "%.6f", dy) : "unknown";
    }

    private static String slabbed$recorderVec(Vec3 vec) {
        return vec == null
                ? "unknown"
                : String.format(
                        java.util.Locale.ROOT,
                        "%.6f,%.6f,%.6f",
                        vec.x,
                        vec.y,
                        vec.z);
    }

    private record ServerUseSnapshot(
            BlockState state,
            double dy,
            double storedDy,
            String heldItem) {
    }

    @WrapOperation(
            method = "handleUseItemOn",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;ackBlockChangesUpTo(I)V")
    )
    private void slabbed$c3ArmAuthorCorrectionAfterAck(
            ServerGamePacketListenerImpl listener,
            int sequence,
            Operation<Void> original
    ) {
        original.call(listener, sequence);
        PlacementDyCorrectionServer.arm(player, SLABBED_C3_PACKET.get());
    }

    @Inject(
            method = "handleUseItemOn",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"),
            cancellable = true
    )
    private void slabbed$finalizeLoweredSameCellSlabMerge(
            ServerboundUseItemOnPacket packet,
            CallbackInfo ci
    ) {
        if (player == null || packet == null) {
            return;
        }
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        if (hit == null) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        Vec3 validationCenter = slabbed$loweredSameCellSlabMergeValidationCenter(pos, packet);
        if (validationCenter == null) {
            return;
        }

        ServerLevel world = player.level();
        if (!slabbed$mayFinalizeSameCellMergeAt(world, pos)) {
            // Vanilla's remaining server-side gates for a player-driven block change sit AFTER this
            // injection point, and this merge writes a block itself. So it must answer the same
            // questions vanilla would before any such write. Reach and hit tolerance already ran
            // upstream, so they are not repeated here. Decline WITHOUT cancelling, leaving vanilla's
            // own path to produce its normal refusal.
            return;
        }
        BlockState state = world.getBlockState(pos);
        BlockState mergedState = state.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        // Opt-in dev trace (default off) — gated by the same property the sibling
        // BlockItemPlacementIntentMixin uses; the gate was previously missing here so these
        // [SLABBED_BETA4_*] probes printed on every server merge. Keep them flag-gated, not shipped-on.
        boolean traceEnabled = Boolean.getBoolean(REPEAT_SEAM_TRACE_OPT_IN);
        if (traceEnabled) {
            System.out.println("[SLABBED_BETA4_REPEAT_SEAM_PLACEMENT_CONTEXT]"
                    + " phase=server-direct-finalization"
                    + " side=SERVER"
                    + " incomingPos=" + pos.toShortString()
                    + " incomingFace=" + hit.getDirection().getSerializedName()
                    + " incomingHit=" + hit.getLocation()
                    + " incomingState=" + state
                    + " incomingDy=" + SlabSupport.getYOffset(world, pos, state)
                    + " heldItem=" + BuiltInRegistries.ITEM.getKey(player.getItemInHand(UseItemOnPacketAccess.hand(packet)).getItem())
                    + " decision=LOWERED_SAME_CELL_SLAB_MERGE");
        }
        double beforeDy = traceEnabled ? SlabSupport.getYOffset(world, pos, state) : 0.0;
        // GOES C2 (design §1.3.4 / §3): re-store the owner's landing dy for the merged DOUBLE at the
        // server-direct merge finalization (the other DOUBLE-merge site besides the vanilla place-RETURN
        // path). The bottom->DOUBLE state swap is a same-block-KIND change, so the removal hook does not
        // fire and the stored value already survives — this makes the re-store EXPLICIT (single-rule),
        // robust to any future change in the removal-hook semantics.
        double ownerStoredDy = SlabAnchorAttachment.storedPlacementDy(world, pos);
        boolean changed = world.setBlock(pos, mergedState, Block.UPDATE_ALL);
        if (changed && !Double.isNaN(ownerStoredDy)) {
            SlabAnchorAttachment.writePlacementDy(world, pos, ownerStoredDy);
        }
        if (traceEnabled) {
            System.out.println("[SLABBED_BETA4_REPEAT_SEAM_PLACEMENT_EXIT]"
                    + " phase=server-direct-finalization"
                    + " side=SERVER"
                    + " target=" + pos.toShortString()
                    + " beforeState=" + state
                    + " beforeDy=" + beforeDy
                    + " afterState=" + world.getBlockState(pos)
                    + " afterDy=" + SlabSupport.getYOffset(world, pos, world.getBlockState(pos))
                    + " setBlockStateDurable=" + (changed ? "YES" : "NO"));
        }
        if (!changed) {
            return;
        }
        // Consume and swing exactly as the running version's own use-item path does (PlayerSwing).
        PlayerSwing.consumeAndSwing(player, UseItemOnPacketAccess.hand(packet));
        ci.cancel();
    }

    @Redirect(
            method = "handleUseItemOn",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;atCenterOf(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 slabbed$compoundFullBlockVisualCenter(Vec3i blockPos, ServerboundUseItemOnPacket packet) {
        Vec3 center = Vec3.atCenterOf(blockPos);
        Vec3 loweredSameCellSlabMergeCenter = null;
        Vec3 beta35ShiftedCenter = null;
        if (blockPos instanceof BlockPos pos && player != null && packet != null) {
            loweredSameCellSlabMergeCenter = slabbed$loweredSameCellSlabMergeValidationCenter(pos, packet);
            beta35ShiftedCenter = slabbed$beta35ShiftedValidationCenter(pos, packet, center);
            // 26.1.2 port: recorder diagnostic side effect deferred until core compile is restored.
            slabbed$logRepeatMergeTolerance(pos, packet, center, loweredSameCellSlabMergeCenter);
        }
        if (loweredSameCellSlabMergeCenter != null) {
            return loweredSameCellSlabMergeCenter;
        }
        if (beta35ShiftedCenter != null) {
            return beta35ShiftedCenter;
        }
        if (!(blockPos instanceof BlockPos pos) || player == null || packet == null) {
            return center;
        }
        // GOES C2 (design §1.4 row 4 / R6, review Mismatch B): the server use-packet distance check must
        // recognise a deep visible full-block body at ANY depth, not only exactly -1.0 — else the deepest
        // aims (owners past ~-2.0) are silently swallowed server-side even when the honest raycast targets
        // them. Shift the validation center by the OWNER'S OWN stored/live dy (stored-first authority),
        // parametric to any depth, gated by the same vanilla per-axis tolerance. This SUBSUMES the old
        // -1.0-pinned compound lane. LANE OVERLAP (fix-round MINOR-3, corrected — the prior "no two lanes
        // claim the same target" claim was FALSE): the beta35 lane above is NOT strictly disjoint from
        // this one — its trigger (isBeta35ShiftedHitTarget) also matches a NEIGHBOR-ABOVE contact object
        // and the HELD item, so a deep FULL BLOCK with e.g. a fence on top, or aimed with a fence in
        // hand, is claimed by beta35 FIRST (it pre-empts by ordering). That is benign, not a two-answer
        // disease: both lanes shift the center by the same owner's stored-first depth authority
        // (getBeta35ShiftedServerValidationYOffset reads the store first via getYOffset, exactly as
        // slabbed$ownerVisibleDy below does), so whichever lane fires produces the same shifted center.
        // This lane is the ANY-DEPTH backstop for ordinary full blocks the beta35 trigger does not match.
        double compoundDy = slabbed$legalCompoundFullBlockVisualHitDy(pos, packet);
        if (Double.isNaN(compoundDy)) {
            return center;
        }
        return center.add(0.0d, compoundDy, 0.0d);
    }

    private Vec3 slabbed$beta35ShiftedValidationCenter(
            BlockPos pos,
            ServerboundUseItemOnPacket packet,
            Vec3 center
    ) {
        ServerLevel world = player.level();
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        if (world == null || hit == null || center == null || !pos.equals(hit.getBlockPos())) {
            return null;
        }
        BlockState state = world.getBlockState(pos);
        double targetDy = SlabSupport.getBeta35ShiftedServerValidationYOffset(world, pos, state);
        if (!Double.isFinite(targetDy) || targetDy >= -EPSILON) {
            return null;
        }
        if (!slabbed$isBeta35ShiftedHitTarget(world, pos, packet)) {
            return null;
        }
        Vec3 shiftedCenter = center.add(0.0d, targetDy, 0.0d);
        Vec3 delta = hit.getLocation().subtract(shiftedCenter);
        return slabbed$isWithinVanillaComponentTolerance(delta) ? shiftedCenter : null;
    }

    private boolean slabbed$isBeta35ShiftedHitTarget(
            ServerLevel world,
            BlockPos pos,
            ServerboundUseItemOnPacket packet
    ) {
        BlockState targetState = world.getBlockState(pos);
        BlockState objectState = world.getBlockState(pos.above());
        ItemStack heldStack = player.getItemInHand(UseItemOnPacketAccess.hand(packet));
        if (SlabSupport.isBeta35FenceWallVariantContactObject(targetState) || targetState.is(Blocks.ANVIL)) {
            return true;
        }
        if (SlabSupport.isBeta35LoweredTrapdoorOrFloorButtonServerHitTarget(world, pos, targetState)) {
            return true;
        }
        if (SlabSupport.isBeta35LoweredRegularDoorServerHitTarget(world, pos, targetState)) {
            return true;
        }
        if (SlabSupport.isBeta35FenceWallVariantContactObject(objectState) || objectState.is(Blocks.ANVIL)) {
            return true;
        }
        if (heldStack != null && heldStack.getItem() instanceof BlockItem blockItem) {
            BlockState heldState = blockItem.getBlock().defaultBlockState();
            return SlabSupport.isBeta35FenceWallVariantContactObject(heldState) || heldState.is(Blocks.ANVIL);
        }
        return false;
    }

    private static boolean slabbed$isWithinVanillaComponentTolerance(Vec3 delta) {
        double tolerance = 1.0000001d;
        return Math.abs(delta.x) < tolerance
                && Math.abs(delta.y) < tolerance
                && Math.abs(delta.z) < tolerance;
    }

    private void slabbed$logRepeatMergeTolerance(
            BlockPos pos,
            ServerboundUseItemOnPacket packet,
            Vec3 center,
            Vec3 loweredSameCellSlabMergeCenter
    ) {
        if (!Boolean.getBoolean(REPEAT_SEAM_TRACE_OPT_IN)) {
            return;
        }
        ServerLevel world = player.level();
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        BlockState state = world == null ? null : world.getBlockState(pos);
        ItemStack heldStack = player.getItemInHand(UseItemOnPacketAccess.hand(packet));
        boolean legalLoweredSameCellMerge = loweredSameCellSlabMergeCenter != null;
        Slabbed.LOGGER.info(
                "[SLABBED_BETA4_REPEAT_SEAM_SERVER_TOLERANCE] packetBlockPos={} state={} dy={} face={} hitVec={} heldItem={} legalLoweredSameCellMerge={} action={} centerBefore={} centerAfter={} reason={}",
                pos.toShortString(),
                state,
                state == null ? "null" : SlabSupport.getYOffset(world, pos, state),
                hit == null ? "null" : hit.getDirection(),
                hit == null ? "null" : hit.getLocation(),
                heldStack == null ? "null" : BuiltInRegistries.ITEM.getKey(heldStack.getItem()),
                legalLoweredSameCellMerge,
                legalLoweredSameCellMerge ? "rewrite_to_lowered_same_cell_slab_merge_hit" : "leave_packet_unchanged",
                center,
                legalLoweredSameCellMerge ? loweredSameCellSlabMergeCenter : center,
                legalLoweredSameCellMerge ? "LOWERED_SAME_CELL_SLAB_MERGE" : "not_lowered_same_cell_merge");
    }

    private Vec3 slabbed$loweredSameCellSlabMergeValidationCenter(
            BlockPos pos,
            ServerboundUseItemOnPacket packet
    ) {
        ServerLevel world = player.level();
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        BlockState state = world == null ? null : world.getBlockState(pos);
        ItemStack heldStack = player.getItemInHand(UseItemOnPacketAccess.hand(packet));
        if (world == null
                || pos == null
                || state == null
                || hit == null
                || !pos.equals(hit.getBlockPos())
                || !(state.getBlock() instanceof SlabBlock)
                || !state.hasProperty(SlabBlock.TYPE)
                || state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                || !state.getFluidState().isEmpty()
                || Math.abs(SlabSupport.getYOffset(world, pos, state) + 0.5d) > EPSILON
                || !SlabSupport.isLoweredSideLaneSlabCarrier(world, pos, state)
                || heldStack == null
                || !(heldStack.getItem() instanceof BlockItem blockItem)
                || !(blockItem.getBlock() instanceof SlabBlock)
                || !state.is(blockItem.getBlock())) {
            return null;
        }
        SlabType targetType = state.getValue(SlabBlock.TYPE);
        if ((targetType == SlabType.BOTTOM && hit.getDirection() != Direction.UP)
                || (targetType == SlabType.TOP && hit.getDirection() != Direction.DOWN)) {
            return null;
        }
        Vec3 hitPos = hit.getLocation();
        if (hitPos == null
                || hitPos.x < pos.getX() - EPSILON
                || hitPos.x > pos.getX() + 1.0d + EPSILON
                || hitPos.z < pos.getZ() - EPSILON
                || hitPos.z > pos.getZ() + 1.0d + EPSILON) {
            return null;
        }
        double visualMinY = targetType == SlabType.BOTTOM ? pos.getY() - 0.5d : pos.getY();
        double visualMaxY = targetType == SlabType.BOTTOM ? pos.getY() : pos.getY() + 0.5d;
        if (hitPos.y < visualMinY - EPSILON || hitPos.y > visualMaxY + EPSILON) {
            return null;
        }
        return hitPos;
    }

    /**
     * GOES C2 depth-parametric successor of the old {@code isLegalCompoundFullBlockVisualHit} boolean:
     * returns the OWNER's own lowering dy (stored-first, else live) to shift the validation center by, or
     * {@link Double#NaN} when the hit is not a legal deep-full-block visual hit. Generalises the old
     * exact-{@code -1.0} gate to any depth (R6); the center is shifted by the true depth, and the visual
     * bounds are parametric in that depth.
     */
    private double slabbed$legalCompoundFullBlockVisualHitDy(BlockPos pos, ServerboundUseItemOnPacket packet) {
        ServerLevel world = player.level();
        BlockHitResult hit = UseItemOnPacketAccess.hitResult(packet);
        if (world == null || hit == null || !pos.equals(hit.getBlockPos())) {
            return Double.NaN;
        }
        BlockState state = world.getBlockState(pos);
        double ownerDy = slabbed$ownerVisibleDy(world, pos, state);
        // Any-depth: lowered by the compound path (marker OR a store-frozen deep owner), not just -1.0.
        if (!(ownerDy < -EPSILON)
                && !SlabAnchorAttachment.isCompoundFullBlockAnchor(world, pos)) {
            return Double.NaN;
        }
        if (!(ownerDy < -EPSILON)) {
            return Double.NaN;
        }
        ItemStack heldStack = player.getItemInHand(UseItemOnPacketAccess.hand(packet));
        boolean ordinaryTargetUse = heldStack != null
                && (heldStack.isEmpty() || !(heldStack.getItem() instanceof BlockItem));
        BlockState heldState = heldStack != null && heldStack.getItem() instanceof BlockItem blockItem
                ? blockItem.getBlock().defaultBlockState()
                : null;
        return LandingHitValidationPolicy.shiftedCenterDy(
                pos, state, ownerDy, hit.getDirection(), hit.getLocation(), heldState, ordinaryTargetUse);
    }

    /** Owner's visible lowering dy: the frozen store first (any depth), else the live lane. */
    private static double slabbed$ownerVisibleDy(ServerLevel world, BlockPos pos, BlockState state) {
        double stored = SlabAnchorAttachment.storedPlacementDy(world, pos);
        if (!Double.isNaN(stored)) {
            return stored;
        }
        return SlabSupport.getYOffset(world, pos, state);
    }

    /**
     * The server-side gates this merge must satisfy on its own, because it writes a block from an
     * injection point that sits ahead of vanilla's remaining checks. Fail closed: a null player or an
     * unexpected state declines the merge.
     *
     * <p>Spectators may not modify the world. Adventure mode may forbid building. The position must
     * lie inside the world. And the player must be allowed to modify THIS position, which is the
     * check that carries spawn protection and the world border.
     */
    private boolean slabbed$mayFinalizeSameCellMergeAt(ServerLevel world, BlockPos pos) {
        return player != null
                && world != null
                && pos != null
                && !player.isSpectator()
                && player.mayBuild()
                && world.isInWorldBounds(pos)
                && world.mayInteract(player, pos);
    }

}
