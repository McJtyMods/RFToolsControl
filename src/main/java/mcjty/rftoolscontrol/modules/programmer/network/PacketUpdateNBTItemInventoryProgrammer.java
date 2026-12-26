package mcjty.rftoolscontrol.modules.programmer.network;

import mcjty.lib.container.GenericContainer;
import mcjty.lib.network.CustomPacketPayload;
import mcjty.lib.network.PlayPayloadContext;
import mcjty.rftoolscontrol.RFToolsControl;
import mcjty.rftoolscontrol.modules.processor.logic.grid.GridInstance;
import mcjty.rftoolscontrol.modules.processor.logic.grid.ProgramCardInstance;
import mcjty.rftoolscontrol.modules.processor.logic.registry.Opcodes;
import mcjty.rftoolscontrol.modules.programmer.ProgrammerModule;
import mcjty.rftoolscontrol.modules.programmer.blocks.ProgrammerTileEntity;
import mcjty.rftoolscontrol.modules.various.VariousModule;
import mcjty.rftoolscontrol.modules.various.items.ProgramCardItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

public record PacketUpdateNBTItemInventoryProgrammer(BlockPos pos, int slotIndex, CompoundTag tagCompound) implements CustomPacketPayload {

    private static final int MAX_NAME_LENGTH = 256;

    public static final ResourceLocation ID = new ResourceLocation(RFToolsControl.MODID, "updatenbtiteminventoryprogrammer");

    public static PacketUpdateNBTItemInventoryProgrammer create(FriendlyByteBuf buf) {
        return new PacketUpdateNBTItemInventoryProgrammer(buf.readBlockPos(), buf.readInt(), buf.readNbt());
    }

    public static PacketUpdateNBTItemInventoryProgrammer create(BlockPos blockPos, int slot, CompoundTag tag) {
        return new PacketUpdateNBTItemInventoryProgrammer(blockPos, slot, tag);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(slotIndex);
        buf.writeNbt(tagCompound);
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    public void handle(PlayPayloadContext ctx) {
        ctx.workHandler().submitAsync(() -> ctx.player().ifPresent(this::save));
    }

    private void save(Player player) {
        if (slotIndex != ProgrammerTileEntity.SLOT_DUMMY && slotIndex != ProgrammerTileEntity.SLOT_CARD) {
            return;
        }
        // Resolve the target from the open server menu before consulting the world.
        if (player.level().isClientSide() || player.isSpectator() || !(player.containerMenu instanceof GenericContainer menu)
                || !(menu.getTe() instanceof ProgrammerTileEntity programmer)
                || menu.getType() != ProgrammerModule.PROGRAMMER_CONTAINER.get()
                || !programmer.getBlockPos().equals(pos) || programmer.getLevel() != player.level()
                || !menu.stillValid(player) || !player.canReach(pos, 0)
                || !player.level().hasChunkAt(pos) || player.level().getBlockEntity(pos) != programmer) {
            return;
        }
        var items = programmer.getItems();
        ItemStack existing = items.getStackInSlot(slotIndex);
        if (existing.isEmpty() || !existing.is(VariousModule.PROGRAM_CARD.get())) {
            return;
        }
        if (tagCompound == null || !(tagCompound.get("grid") instanceof ListTag grid)
                || (tagCompound.contains("name") && !tagCompound.contains("name", Tag.TAG_STRING))
                || grid.size() > ProgrammerTileEntity.GRID_WIDTH * ProgrammerTileEntity.GRID_HEIGHT
                || !CardDataLimits.accepts(grid)) {
            return;
        }
        String name = tagCompound.getString("name");
        if (name.length() > MAX_NAME_LENGTH) {
            return;
        }
        ItemStack updated = existing.copy();
        try {
            ProgramCardInstance program = readProgram(grid);
            if (program == null) {
                return;
            }
            program.writeToNBT(updated);
        } catch (RuntimeException invalidParameter) {
            // Legacy parameter readers can throw for invalid types, directions or values.
            return;
        }
        if (!CardDataLimits.accepts(updated.getTag().get("grid"))) {
            return;
        }
        ProgramCardItem.setCardName(updated, name);
        if (!ItemStack.matches(existing, updated)) {
            items.setStackInSlot(slotIndex, updated);
            programmer.setChanged();
        }
    }

    @Nullable
    private static ProgramCardInstance readProgram(ListTag grid) {
        ProgramCardInstance program = ProgramCardInstance.newInstance();
        for (Tag entry : grid) {
            if (!(entry instanceof CompoundTag cell) || !cell.contains("x", Tag.TAG_INT) || !cell.contains("y", Tag.TAG_INT)) {
                return null;
            }
            int x = cell.getInt("x");
            int y = cell.getInt("y");
            var opcode = Opcodes.OPCODES.get(cell.getString("id"));
            if (x < 0 || x >= ProgrammerTileEntity.GRID_WIDTH || y < 0 || y >= ProgrammerTileEntity.GRID_HEIGHT
                    || opcode == null || !(cell.get("pars") instanceof ListTag parameters)
                    || parameters.size() != opcode.getParameters().size()) {
                return null;
            }
            var instruction = GridInstance.readFromNBT(cell);
            if (instruction == null || instruction.getParameters().size() != parameters.size()) {
                return null;
            }
            program.putGridInstance(x, y, instruction);
        }
        return program.getGridInstances().size() == grid.size() ? program : null;
    }
}
