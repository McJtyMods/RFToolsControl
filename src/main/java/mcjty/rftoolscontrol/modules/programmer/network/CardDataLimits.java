package mcjty.rftoolscontrol.modules.programmer.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class CardDataLimits {

    // Leave room for the containing inventory, block entity and chunk when saved.
    private static final int MAX_DEPTH = 32;
    private static final int MAX_SIZE = 128 * 1024;

    private CardDataLimits() {
    }

    static boolean accepts(Tag data) {
        return withinDepth(data, MAX_DEPTH) && data.sizeInBytes() <= MAX_SIZE;
    }

    private static boolean withinDepth(Tag tag, int remaining) {
        if (remaining < 0) {
            return false;
        }
        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) {
                if (!withinDepth(compound.get(key), remaining - 1)) {
                    return false;
                }
            }
        } else if (tag instanceof ListTag list) {
            for (Tag child : list) {
                if (!withinDepth(child, remaining - 1)) {
                    return false;
                }
            }
        }
        return true;
    }
}
