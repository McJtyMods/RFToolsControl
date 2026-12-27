package mcjty.rftoolscontrol.modules.programmer.network;

import mcjty.lib.container.GenericContainer;
import mcjty.rftoolscontrol.RFToolsControl;
import mcjty.rftoolscontrol.modules.processor.logic.grid.ProgramCardInstance;
import mcjty.rftoolscontrol.modules.processor.logic.registry.Opcodes;
import mcjty.rftoolscontrol.modules.programmer.ProgrammerModule;
import mcjty.rftoolscontrol.modules.programmer.blocks.ProgrammerTileEntity;
import mcjty.rftoolscontrol.modules.various.VariousModule;
import mcjty.rftoolscontrol.modules.various.items.ProgramCardItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PacketUpdateNBTItemInventoryProgrammer(BlockPos pos, int slotIndex, ItemStack card) implements CustomPacketPayload {

    private static final int MAX_NAME_LENGTH = 256;

    public static final Identifier ID = Identifier.fromNamespaceAndPath(RFToolsControl.MODID, "updatenbtiteminventoryprogrammer");
    public static final CustomPacketPayload.Type<PacketUpdateNBTItemInventoryProgrammer> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, PacketUpdateNBTItemInventoryProgrammer> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PacketUpdateNBTItemInventoryProgrammer::pos,
            ByteBufCodecs.INT, PacketUpdateNBTItemInventoryProgrammer::slotIndex,
            ItemStack.OPTIONAL_STREAM_CODEC, PacketUpdateNBTItemInventoryProgrammer::card,
            PacketUpdateNBTItemInventoryProgrammer::new
    );

    public static PacketUpdateNBTItemInventoryProgrammer create(BlockPos blockPos, int slot, ItemStack card) {
        return new PacketUpdateNBTItemInventoryProgrammer(blockPos, slot, card);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext ctx) {
        ctx.enqueueWork(() -> save(ctx.player()));
    }

    private void save(Player player) {
        if (slotIndex != ProgrammerTileEntity.SLOT_DUMMY && slotIndex != ProgrammerTileEntity.SLOT_CARD) {
            return;
        }
        // Resolve the target from the open server menu before consulting the world.
        if (player.level().isClientSide() || player.isSpectator() || !player.isAlive()
                || !(player.containerMenu instanceof GenericContainer menu) || menu.getPlayer() != player
                || !(menu.getBe() instanceof ProgrammerTileEntity programmer)
                || menu.getType() != ProgrammerModule.PROGRAMMER_CONTAINER.get()
                || !programmer.getBlockPos().equals(pos) || programmer.getLevel() != player.level()
                || !menu.stillValid(player) || !player.isWithinBlockInteractionRange(pos, 0)
                || !player.level().hasChunkAt(pos) || player.level().getBlockEntity(pos) != programmer) {
            return;
        }
        var items = programmer.getItems();
        ItemStack existing = items.getStackInSlot(slotIndex);
        if (existing.isEmpty() || !existing.is(VariousModule.PROGRAM_CARD.get())
                || card.isEmpty() || !card.is(VariousModule.PROGRAM_CARD.get())) {
            return;
        }
        ProgramCardInstance program = card.get(VariousModule.PROGRAM_CARD_DATA.get());
        String name = ProgramCardItem.getCardName(card);
        if (program == null || name.length() > MAX_NAME_LENGTH
                || program.gridInstances().size() > ProgrammerTileEntity.GRID_WIDTH * ProgrammerTileEntity.GRID_HEIGHT) {
            return;
        }
        for (var entry : program.gridInstances().entrySet()) {
            var cell = entry.getKey();
            var instruction = entry.getValue();
            var opcode = Opcodes.OPCODES.get(instruction.getId());
            if (cell.x() < 0 || cell.x() >= ProgrammerTileEntity.GRID_WIDTH
                    || cell.y() < 0 || cell.y() >= ProgrammerTileEntity.GRID_HEIGHT
                    || opcode == null || instruction.getParameters().size() != opcode.getParameters().size()) {
                return;
            }
        }
        var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        if (ProgramCardInstance.CODEC.encodeStart(ops, program).result().filter(CardDataLimits::accepts).isEmpty()) {
            return;
        }
        ItemStack updated = existing.copy();
        updated.set(VariousModule.PROGRAM_CARD_DATA.get(), program);
        ProgramCardItem.setCardName(updated, name);
        if (!ItemStack.matches(existing, updated)) {
            items.setStackInSlot(slotIndex, updated);
            programmer.setChanged();
        }
    }
}
