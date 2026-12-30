package com.mcdev.signalworks;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

class HallGallery extends Hall {
    final HallGrid grid;
    HallGallery(HallGrid grid) {
        super(grid.lines.level);
        this.grid=grid;
    }

    static ItemStack gear(String id) { return item(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)),1); }

    static ItemStack item(ItemLike type,int count) { return new ItemStack(type,count); }
    static ItemStack name(ItemStack stack,String text) {
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(text));
        return stack;
    }

    void stock(BlockPos pos,Direction face,String name,ItemStack... items) {
        level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING,face));
        var crate=(BarrelBlockEntity)level.getBlockEntity(pos);
        crate.applyComponentsFromItemStack(name(item(Blocks.BARREL,1),name));
        for (int i=0;i<items.length;i++) crate.setItem(i,items[i]);
        crate.setChanged();
    }

    void displayBox(int x,int z,Direction dir,String label,ItemStack... items) {
        stock(p(x,1,z),dir,label,items);
        slab(x,2,z,Blocks.POLISHED_BLACKSTONE_SLAB,false);
        text(x,2.1,z,dir,GOLD,Math.min(.95,4./label.length()),label);
    }

    void console(int x,int z,Direction front,HallGrid.Hub hub,String name) {
        put(x,1,z,NIGHT);
        gridView(x,z,front,name);
        hub.wired(p(x,2,z),DeviceKind.COMPUTER,front,name);
    }

    void gridView(int x,int z,Direction front,String name) {
        text(x,1.42,z,front,AQUA,Math.min(.85,3.8/name.length()),name);
    }

    void stand(int x,int z,Direction face,int size,String name,String hint,int tone) {
        int dx=face.getClockWise().getStepX(),dz=face.getClockWise().getStepZ();
        for(int s:new int[]{-1,1}) {
            put(x+s*size*dx,1,z+s*size*dz,NIGHT);
            put(x+s*size*dx,2,z+s*size*dz,BRASS);
        }
        board(x,3,z,face,size,tone,name,hint);
    }

    void motor(BlockPos pos,Direction face,int speed) {
        var motor=mod("create:creative_motor");
        level.setBlockAndUpdate(pos,motor.defaultBlockState().setValue(BlockStateProperties.FACING,face));
        var drive=(CreativeMotorBlockEntity)level.getBlockEntity(pos);
        drive.generatedSpeed.setValue(speed);
        drive.updateGeneratedRotation();
    }
}
