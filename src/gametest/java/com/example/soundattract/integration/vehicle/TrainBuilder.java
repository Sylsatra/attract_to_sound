package com.example.soundattract.integration.vehicle;

import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

final class TrainBuilder {
    static final int LENGTH = 7;
    private final ServerLevel level;
    private final BlockPos start;
    private StationBlockEntity station;
    private Set<UUID> before;

    TrainBuilder(ServerLevel level, BlockPos start) {
        this.level = level;
        this.start = start;
    }

    static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(id)).orElseThrow();
    }

    void layTracks(int from, int to) {
        BlockState track = with(block("create:track").defaultBlockState(), "shape", "xo");
        for (int x = from; x <= to; x++) level.setBlock(start.offset(x, 0, 0), track, 3);
        placeStation();
    }

    BlockPos layTracksIntoPortal(int from, int portal) {
        BlockPos middle = start.offset(portal, 0, 0);
        for (int side = -4; side <= 4; side++) {
            for (int up = -1; up <= 7; up++) {
                boolean frame = Math.abs(side) == 4 || up == -1 || up == 7;
                level.setBlock(middle.offset(0, up, side), frame ? net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()
                        : net.minecraft.world.level.block.Blocks.NETHER_PORTAL.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z), 2 | 16);
            }
        }
        ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos other = new BlockPos(middle.getX() / 8, 70, middle.getZ() / 8);
        if (nether.getPortalForcer().findPortalAround(other, true, nether.getWorldBorder()).isEmpty()) {
            nether.getPortalForcer().createPortal(other, Direction.Axis.Z);
        }
        layTracks(from, portal - 1);
        return middle.west();
    }

    void continueBehindPortal(BlockPos last, int length) {
        try {
            var field = TrackBlockEntity.class.getDeclaredField("boundLocation");
            field.setAccessible(true);
            if (level.getBlockEntity(last) == null) throw new IllegalStateException("the track does not lead into the portal: "
                    + level.getBlockState(last) + ", then " + level.getBlockState(last.east()));
            var bound = (net.createmod.catnip.data.Pair<?, ?>) field.get(level.getBlockEntity(last));
            @SuppressWarnings("unchecked")
            ServerLevel there = level.getServer().getLevel((net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>) bound.getFirst());
            BlockPos out = (BlockPos) bound.getSecond();
            String shape = there.getBlockState(out).getValue(TrackBlock.SHAPE).getSerializedName();
            Direction away = switch (shape) {
                case "te" -> Direction.WEST;
                case "tw" -> Direction.EAST;
                case "tn" -> Direction.SOUTH;
                default -> Direction.NORTH;
            };
            BlockState track = with(block("create:track").defaultBlockState(), "shape", away.getAxis() == Direction.Axis.X ? "xo" : "zo");
            for (int i = 1; i <= length; i++) {
                BlockPos at = out.relative(away, i);
                there.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
                for (int side = -4; side <= 4; side++) for (int up = -1; up <= 7; up++) {
                    there.setBlock(at.relative(away.getClockWise(), side).above(up), (up == -1 ? net.minecraft.world.level.block.Blocks.STONE
                            : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 2 | 16);
                }
                there.setBlock(at, track, 3);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    void layBend(int from, int bend, int radius, int after) {
        layTracks(from, bend);
        BlockState along = with(block("create:track").defaultBlockState(), "shape", "zo");
        BlockPos in = start.offset(bend, 0, 0), out = start.offset(bend + radius, 0, radius);
        for (int z = 0; z <= after; z++) level.setBlock(out.offset(0, 0, z), along, 3);
        for (BlockPos end : new BlockPos[]{in, out}) level.setBlock(end, level.getBlockState(end).setValue(TrackBlock.HAS_BE, true), 3);
        Vec3 up = new Vec3(0, 1, 0), east = new Vec3(1, 0, 0), north = new Vec3(0, 0, -1);
        BezierConnection curve = new BezierConnection(Couple.create(in, out),
                Couple.create(Vec3.atBottomCenterOf(in).add(0.5, 0, 0), Vec3.atBottomCenterOf(out).add(0, 0, -0.5)),
                Couple.create(east, north), Couple.create(up, up), true, false, TrackMaterial.ANDESITE);
        ((TrackBlockEntity) level.getBlockEntity(in)).addConnection(curve);
        ((TrackBlockEntity) level.getBlockEntity(out)).addConnection(curve.secondary());
    }

    private void placeStation() {
        BlockPos at = start.offset(0, 0, 4);
        level.setBlock(at, block("create:track_station").defaultBlockState(), 3);
        station = (StationBlockEntity) level.getBlockEntity(at);
        set("targetTrack", start.subtract(at));
        set("targetDirection", Direction.AxisDirection.NEGATIVE);
    }

    private void set(String field, Object value) {
        try {
            var target = station.edgePoint.getClass().getDeclaredField(field);
            target.setAccessible(true);
            target.set(station.edgePoint, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    boolean isStationReady() {
        return station.getStation() != null;
    }

    Direction buildCarriage() {
        before = new HashSet<>(Create.RAILWAYS.trains.keySet());
        station.tryEnterAssemblyMode();
        Direction ahead = station.getAssemblyDirection();
        BlockPos first = start.relative(ahead);
        BlockState bogey = with(block("create:small_bogey").defaultBlockState(), "axis", "x");
        level.setBlock(first.above(), bogey, 3);
        level.setBlock(first.relative(ahead, LENGTH - 2).above(), bogey, 3);
        BlockState casing = block("create:railway_casing").defaultBlockState();
        for (int along = -1; along < LENGTH; along++) {
            for (int side = -1; side <= 1; side++) {
                BlockPos at = first.relative(ahead, along).offset(0, 2, side);
                level.setBlock(at, casing, 3);
                if (side != 0 || along == -1 || along == LENGTH - 1) level.setBlock(at.above(), casing, 3);
            }
        }
        level.setBlock(first.relative(ahead, 3).above(3), block("create:red_seat").defaultBlockState(), 3);
        level.setBlock(first.relative(ahead, 2).above(3), block("create:controls").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, ahead), 3);
        BlockPos a = first.relative(ahead, -1), b = first.relative(ahead, LENGTH - 1);
        level.addFreshEntity(new SuperGlueEntity(level, new AABB(Math.min(a.getX(), b.getX()), a.getY() + 1, a.getZ() - 1,
                Math.max(a.getX(), b.getX()) + 1, a.getY() + 5, a.getZ() + 2)));
        return ahead;
    }

    Train assemble() {
        station.assemble(UUID.randomUUID());
        for (Train train : Create.RAILWAYS.trains.values()) if (!before.contains(train.id)) return train;
        String why = "?";
        for (var field : StationBlockEntity.class.getDeclaredFields()) {
            if (!field.getName().equals("lastException")) continue;
            try {
                field.setAccessible(true);
                Object thrown = field.get(station);
                why = thrown == null ? "no exception" : String.valueOf(((com.simibubi.create.content.contraptions.AssemblyException) thrown).component);
            } catch (ReflectiveOperationException ignored) { }
        }
        throw new IllegalStateException("the station built no train: " + why);
    }

    static void drive(Train train, double blocksPerTick) {
        train.leaveStation();
        train.manualTick = true;
        train.targetSpeed = blocksPerTick;
        train.approachTargetSpeed(1);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState with(BlockState state, String name, String value) {
        Property property = state.getBlock().getStateDefinition().getProperty(name);
        return state.setValue(property, (Comparable) property.getValue(value).orElseThrow());
    }
}
