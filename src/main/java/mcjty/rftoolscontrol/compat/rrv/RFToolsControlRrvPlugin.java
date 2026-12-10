package mcjty.rftoolscontrol.compat.rrv;

import cc.cassian.rrv.api.ReliableRecipeViewerClientPlugin;
import cc.cassian.rrv.api.recipe.ItemView;
import cc.cassian.rrv.common.builtin.crafting.CraftingClientRecipeType;
import mcjty.lib.compat.rrv.RrvCompatibility;
import mcjty.lib.compat.rrv.RrvCraftingTransfer;
import mcjty.rftoolscontrol.modules.various.VariousModule;
import mcjty.rftoolscontrol.modules.various.blocks.WorkbenchTileEntity;
import mcjty.rftoolscontrol.modules.various.client.GuiWorkbench;

public class RFToolsControlRrvPlugin implements ReliableRecipeViewerClientPlugin {

    @Override
    public void onIntegrationInitialize() {
        if (RrvCompatibility.isSupported()) {
            RrvCraftingTransfer.registerCraftingGrid(GuiWorkbench.class, WorkbenchTileEntity.SLOT_CRAFTINPUT);
            ItemView.addClientReloadCallback(() -> ItemView.addWorkstation(CraftingClientRecipeType.INSTANCE,
                    VariousModule.WORKBENCH.block().get().asItem()));
        }
    }
}
