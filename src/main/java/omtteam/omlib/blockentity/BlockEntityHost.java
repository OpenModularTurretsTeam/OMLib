package omtteam.omlib.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The position and removal state of the block entity behind a host interface ({@code CamoHost}, {@code OwnedHost}).
 * <p>
 * The methods have their own names on purpose: an interface method named like a {@link BlockEntity} method
 * ({@code getBlockPos}, {@code isRemoved}) is not renamed to the runtime name (intermediary on Fabric, SRG on Forge),
 * because the interface does not extend {@code BlockEntity}. The block entity then does not implement it in a release
 * jar, which only fails there (AbstractMethodError), never in a development run. The defaults call the real methods
 * from here, where the remapper renames them.
 */
public interface BlockEntityHost {
    /** The position of this block entity. */
    default BlockPos hostPos() {
        return ((BlockEntity) this).getBlockPos();
    }

    /** Whether the block entity was removed from the world. */
    default boolean isHostRemoved() {
        return ((BlockEntity) this).isRemoved();
    }
}
