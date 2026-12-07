/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.siberanka.twilight.network.DialogTrace;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponse;
import org.cloudburstmc.protocol.bedrock.packet.BlockEntityDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.geysermc.geyser.inventory.*;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.level.block.property.ChestType;
import org.geysermc.geyser.level.block.property.Properties;
import org.geysermc.geyser.level.physics.Direction;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.inventory.chest.DoubleChestInventoryTranslator;
import org.geysermc.geyser.translator.level.block.entity.BlockEntityTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;

import java.util.concurrent.TimeUnit;

/** A deliberately read-only virtual inventory owned by Geyser's event loop.
 * No Java inventory is opened; no request is forwarded to a Java container.
 * The diagnostic changes only fake slots, then closes normally. */
public final class PersistentDialogViewer {
    private PersistentDialogViewer(){}
    // Vanilla server windows are 1..100. Keep this outside that range on Java;
    // Geyser maps it to an ordinary Bedrock window id.
    private static final int JAVA_ID=2_000_000_099;
    private static final Translator TRANSLATOR=new Translator();

    private static final class Viewer extends Container {
        boolean prepared;
        Viewer(GeyserSession session){
            super(session,"Twilight glyph viewer "+ViewerPalette.MARKER,JAVA_ID,ViewerPalette.SLOTS,ContainerType.GENERIC_9X6);
        }
        @Override public boolean shouldConfirmContainerClose(){return false;}
    }

    public static boolean owns(GeyserSession session){
        var holder=session.getInventoryHolder();
        return holder!=null&&holder.inventory() instanceof Viewer;
    }

    public enum OpenResult {
        OPENED("Viewer queued. Watch the glyph gallery change three times without closing. All slots are read-only."),
        NO_PALETTE("No viewer palette in offered pack."),
        NOT_READY("Bedrock connection is not initialized."),
        FORM_OPEN("A Geyser form is still open. Dismiss it before testing."),
        INVENTORY_OPEN("Geyser still has an inventory holder. Close the inventory and retry."),
        CLOSING("Geyser is waiting for a container-close acknowledgement. Reconnect if this persists."),
        CURSOR_ITEM("Geyser has an item on the inventory cursor. Return it to a slot first."),
        NO_SPACE("No safe virtual chest block pair was available. Move to a clear area."),
        BRIDGE_CLOSED("Dialog bridge is stopped or tracing is disabled."),
        HOOK_MISSING("Inventory transaction safety hook is not installed."),
        FAILED("Viewer preparation failed. See DialogTrace.");
        private final String message;
        OpenResult(String message){this.message=message;}
        public String message(){return message;}
    }
    public static OpenResult open(GeyserSession session,ViewerPalette palette){
        if(palette==null)return OpenResult.NO_PALETTE;
        if(session.getUpstream().isClosed()||!session.getUpstream().isInitialized())return OpenResult.NOT_READY;
        if(session.hasFormOpen())return OpenResult.FORM_OPEN;
        if(session.getInventoryHolder()!=null)return OpenResult.INVENTORY_OPEN;
        if(session.isClosingInventory())return OpenResult.CLOSING;
        if(!session.getPlayerInventory().getCursor().isEmpty())return OpenResult.CURSOR_ITEM;
        // Explicit admin preview, with no active form or inventory: discard a stranded
        // dialog manager reference through its normal no-action close path.
        if(session.getDialogManager().open()!=null){
            session.getDialogManager().close();
            DialogTrace.log(session,"viewer recovered dialog holder without active form");
        }
        // With no holder and no close confirmation outstanding, there is no pending
        // inventory to display. The stock latency handler also clears this state.
        if(session.getPendingOrCurrentBedrockInventoryId()!=-1){
            session.setPendingOrCurrentBedrockInventoryId(-1);
            DialogTrace.log(session,"viewer recovered orphaned pending inventory id");
        }
        if(session.hasFormOpen())return OpenResult.FORM_OPEN;
        var inventory=new Viewer(session);
        var holder=new InventoryHolder<Container>(session,inventory,TRANSLATOR);
        setFrame(session,inventory,palette.frame(0));
        try{
            InventoryUtils.openInventory(holder);
        }catch(RuntimeException|LinkageError failure){
            DialogTrace.log(session,"viewer preparation error="+failure.getClass().getSimpleName());
            if(session.getInventoryHolder()==holder)close(session);
            return OpenResult.FAILED;
        }
        if(session.getInventoryHolder()!=holder)return OpenResult.NO_SPACE;
        DialogTrace.log(session,"viewer opened bedrockId="+holder.bedrockId());
        // Bounded diagnostic updates. Every callback checks exact holder identity;
        // a normal chest or a new session can never receive the old preview's update.
        for(int phase=1;phase<=3;phase++){
            final int next=phase;
            session.scheduleInEventLoop(()->{
                if(session.getInventoryHolder()!=holder||!inventory.isDisplayed()||holder.pending())return;
                setFrame(session,inventory,palette.frame(next*7));
                holder.updateInventory();
                DialogTrace.log(session,"viewer update phase="+next+" same bedrockId="+holder.bedrockId());
            },phase*4L,TimeUnit.SECONDS);
        }
        session.scheduleInEventLoop(()->{
            if(session.getInventoryHolder()==holder)close(session);
        },30,TimeUnit.SECONDS);
        return OpenResult.OPENED;
    }
    private static void setFrame(GeyserSession session,Viewer inventory,int[] slots){
        for(int i=0;i<ViewerPalette.SLOTS;i++){
            int count=slots[i];
            inventory.setItem(i,count==0?GeyserItemStack.EMPTY:GeyserItemStack.of(session,Items.PAPER.javaId(),count),session);
        }
    }
    public static void resync(GeyserSession session){
        if(!owns(session))return;
        var holder=session.getInventoryHolder();
        InventoryUtils.updateCursor(session);
        if(holder.inventory().isDisplayed())holder.updateInventory();
    }
    public static void close(GeyserSession session){
        if(!owns(session))return;
        var holder=session.getInventoryHolder();
        InventoryUtils.closeInventory(session,holder,true);
        // A not-yet-displayed inventory will never send a close response.
        if(!session.isClosingInventory())session.setPendingOrCurrentBedrockInventoryId(-1);
        DialogTrace.log(session,"viewer closed");
    }

    private static final class Translator extends DoubleChestInventoryTranslator {
        Translator(){super(ViewerPalette.SLOTS);}
        @Override protected boolean shouldHandleRequestFirst(ItemStackRequestAction action,Container inventory){return true;}
        @Override protected ItemStackResponse translateSpecialRequest(GeyserSession session,Container inventory,ItemStackRequest request){
            return rejectRequest(request,false);
        }
        @Override public boolean prepareInventory(GeyserSession session,Container container){
            if(!(container instanceof Viewer viewer))return false;
            // Always a fake pair. Do not reuse or rename an actual chest.
            Vector3i pos=InventoryUtils.findAvailableWorldSpace(session);
            if(pos==null)return false;
            Vector3i pair=pos.add(Vector3i.UNIT_X);
            var world=session.getGeyser().getWorldManager();
            if(world.blockAt(session,pos).block().blockEntityType()!=null||
                    world.blockAt(session,pair).block().blockEntityType()!=null)return false;
            int javaState=Blocks.CHEST.defaultBlockState().withValue(Properties.HORIZONTAL_FACING,Direction.NORTH)
                    .withValue(Properties.CHEST_TYPE,ChestType.SINGLE).javaId();
            var definition=session.getBlockMappings().getVanillaBedrockBlock(javaState);
            container.setHolderPosition(pos);
            viewer.prepared=true;
            for(Vector3i location:new Vector3i[]{pos,pair}){
                Vector3i other=location.equals(pos)?pair:pos;
                var block=new UpdateBlockPacket();
                block.setDataLayer(0);block.setBlockPosition(location);block.setDefinition(definition);
                block.getFlags().addAll(UpdateBlockPacket.FLAG_ALL_PRIORITY);session.sendUpstreamPacket(block);
                NbtMap tag=BlockEntityTranslator.getConstantBedrockTag("Chest",location)
                        .putInt("pairx",other.getX()).putInt("pairz",other.getZ())
                        .putBoolean("pairlead",location.equals(pair)).putString("CustomName",container.getTitle()).build();
                var data=new BlockEntityDataPacket();data.setBlockPosition(location);data.setData(tag);
                session.sendUpstreamPacket(data);
            }
            return true;
        }
        @Override public void closeInventory(GeyserSession session,Container container,boolean force){
            if(container instanceof Viewer viewer&&viewer.prepared){
                super.closeInventory(session,container,force);
                viewer.prepared=false;
            }
        }
    }
}
