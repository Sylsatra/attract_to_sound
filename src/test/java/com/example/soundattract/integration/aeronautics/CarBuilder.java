package com.example.soundattract.integration.aeronautics;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class CarBuilder {
    private CarBuilder() {}

    static void build(AeroSwarmScenarios.Setter set) {
        for (int x : new int[]{-3, 3}) {
            for (int side : new int[]{-1, 1}) {
                Direction out = side < 0 ? Direction.NORTH : Direction.SOUTH;
                set.block(new BlockPos(x, 0, side), AeroSwarmScenarios.block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, out));
                set.block(new BlockPos(x, 0, side * 2), AeroSwarmScenarios.block("offroad:wheel_mount").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out));
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(-4, 1, -1, 4, 1, 1)) set.block(pos, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int x = -4; x <= 4; x++) set.block(new BlockPos(x, 0, 0), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(-4, 2, -1, 1, 2, 1)) {
            if (pos.getX() == -4 || pos.getZ() != 0) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
        }
        for (BlockPos pos : BlockPos.betweenClosed(2, 2, -1, 2, 3, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
        set.block(new BlockPos(1, 2, 0), AeroSwarmScenarios.block("create:red_seat").defaultBlockState());
    }

    static void parts(ServerSubLevel car, Consumer<BlockEntity> use) {
        var box = car.getPlot().getBoundingBox();
        List<BlockEntity> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockEntity part = car.getLevel().getBlockEntity(pos);
            if (part != null) found.add(part);
        }
        found.forEach(use);
    }

    static void fitTires(ServerSubLevel car) {
        parts(car, part -> {
            if (!part.getClass().getSimpleName().equals("WheelMountBlockEntity")) return;
            try {
                ((Container) part.getClass().getMethod("getInventory").invoke(part)).setItem(0,
                        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("offroad:large_tire"))));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    static void motors(ServerSubLevel car, int speed) {
        parts(car, part -> {
            if (!(part instanceof CreativeMotorBlockEntity motor)) return;
            boolean north = part.getBlockState().getValue(BlockStateProperties.FACING) == Direction.NORTH;
            int value = north ? speed : -speed;
            try {
                var field = CreativeMotorBlockEntity.class.getDeclaredField("generatedSpeed");
                field.setAccessible(true);
                Object scroll = field.get(motor);
                scroll.getClass().getMethod("setValue", int.class).invoke(scroll, value);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }
}
