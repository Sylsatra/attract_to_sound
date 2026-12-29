package com.example.soundattract.platform;

import com.example.soundattract.platform.common.NeoForge;
import com.example.soundattract.platform.event.AddReloadListenerEvent;
import com.example.soundattract.platform.event.PlayLevelSoundEvent;
import com.example.soundattract.platform.event.RegisterCommandsEvent;
import com.example.soundattract.platform.event.TagsUpdatedEvent;
import com.example.soundattract.platform.event.tick.*;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import com.example.soundattract.platform.event.entity.EntityMountEvent;
import com.example.soundattract.platform.event.entity.ProjectileImpactEvent;
import com.example.soundattract.platform.event.entity.living.LivingIncomingDamageEvent;
import com.example.soundattract.platform.event.entity.living.LivingChangeTargetEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.event.entity.living.LivingDeathEvent;
import com.example.soundattract.platform.event.entity.living.LivingDestroyBlockEvent;
import com.example.soundattract.platform.event.entity.living.LivingEvent;
import com.example.soundattract.platform.event.entity.living.LivingKnockBackEvent;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.event.entity.player.PlayerInteractEvent;
import com.example.soundattract.platform.event.level.BlockEvent;
import com.example.soundattract.platform.event.level.ChunkEvent;
import com.example.soundattract.platform.event.level.ExplosionEvent;
import com.example.soundattract.platform.event.level.LevelEvent;
import com.example.soundattract.platform.event.level.PistonEvent;
import com.example.soundattract.platform.event.server.ServerAboutToStartEvent;
import com.example.soundattract.platform.event.server.ServerStartedEvent;
import com.example.soundattract.platform.event.server.ServerStartingEvent;
import com.example.soundattract.platform.event.server.ServerStoppedEvent;
import com.example.soundattract.platform.event.server.ServerStoppingEvent;
import com.example.soundattract.platform.eventbus.api.Event;
import com.example.soundattract.platform.eventbus.api.EventPriority;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/** Every event the shared code listens to must come from the real thing happening in the game. */
public final class PlatformEventGameTests {
    private static final Set<Class<?>> SEEN = ConcurrentHashMap.newKeySet();
    private static volatile List<Event> recorded;

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Event.class, event -> {
            SEEN.add(event.getClass());
            List<Event> list = recorded;
            if (list != null) synchronized (list) { list.add(event); }
            if (event instanceof ServerStoppedEvent) {
                boolean all = SEEN.containsAll(Set.of(ServerStoppingEvent.class, LevelEvent.Unload.class, ChunkEvent.Unload.class));
                System.out.println("PLATFORM STOP EVENTS " + (all ? "OK" : "MISSING") + " " + SEEN.stream()
                        .map(Class::getSimpleName).collect(Collectors.toCollection(TreeSet::new)));
            }
        });
    }

    private static List<Event> during(Runnable action) {
        List<Event> list = new ArrayList<>();
        recorded = list;
        try {
            action.run();
        } finally {
            recorded = null;
        }
        return list;
    }

    private static <T extends Event> void require(List<Event> events, Class<T> type, Predicate<T> matching) {
        boolean found;
        synchronized (events) {
            found = events.stream().filter(type::isInstance).map(type::cast).anyMatch(matching);
        }
        if (!found) throw new GameTestAssertException(type.getName() + " did not fire; seen " + events.stream()
                .map(e -> e.getClass().getSimpleName()).collect(Collectors.toCollection(TreeSet::new)));
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "platform:startup")
    public void startupAndTicks(GameTestHelper helper) {
        helper.runAfterDelay(3, () -> {
            for (Class<?> type : List.of(ServerAboutToStartEvent.class, ServerStartingEvent.class, ServerStartedEvent.class,
                    RegisterCommandsEvent.class, TagsUpdatedEvent.class, AddReloadListenerEvent.class,
                    ServerTickEvent.Post.class, LevelTickEvent.Post.class)) {
                if (!SEEN.contains(type)) throw new GameTestAssertException(type.getName() + " did not fire");
            }
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "platform:entities")
    public void entities(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        Cow[] cow = new Cow[1];
        require(during(() -> cow[0] = helper.spawn(EntityType.COW, 2, 1, 2)), EntityJoinLevelEvent.class,
                e -> e.getEntity() == cow[0] && e.getLevel() == level && !e.loadedFromDisk());
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 4, 1, 2);
        Pig pig = helper.spawn(EntityType.PIG, 4, 1, 4);

        require(during(() -> zombie.startRiding(pig, true)), EntityMountEvent.class,
                e -> e.getEntityMounting() == zombie && e.getEntityBeingMounted() == pig);
        zombie.stopRiding();
        require(during(() -> zombie.setTarget(cow[0])), LivingChangeTargetEvent.class,
                e -> e.getEntity() == zombie && e.getNewAboutToBeSetTarget() == cow[0]
                        && e.getTargetType() == LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        require(during(() -> cow[0].getVisibilityPercent(zombie)), LivingEvent.LivingVisibilityEvent.class,
                e -> e.getEntity() == cow[0] && e.getLookingEntity() == zombie);

        List<Event> hit = during(() -> cow[0].hurt(level.damageSources().mobAttack(zombie), 2));
        require(hit, LivingIncomingDamageEvent.class, e -> e.getEntity() == cow[0] && e.getAmount() == 2);
        require(hit, LivingDamageEvent.Pre.class, e -> e.getEntity() == cow[0] && e.getSource().getEntity() == zombie);
        require(hit, LivingKnockBackEvent.class, e -> e.getEntity() == cow[0]);
        require(during(cow[0]::kill), LivingDeathEvent.class, e -> e.getEntity() == cow[0]);
        require(during(pig::discard), EntityLeaveLevelEvent.class, e -> e.getEntity() == pig && e.getLevel() == level);

        Piglin piglin = helper.spawn(EntityType.PIGLIN, 6, 1, 6);
        piglin.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET);
        require(during(() -> StartAttacking.<Piglin>create(mob -> true, mob -> Optional.of(zombie))
                .tryStart(level, piglin, level.getGameTime())), LivingChangeTargetEvent.class,
                e -> e.getEntity() == piglin && e.getNewAboutToBeSetTarget() == zombie
                        && e.getTargetType() == LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "platform:world")
    public void world(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        BlockPos placed = helper.absolutePos(new BlockPos(1, 1, 1));
        require(during(() -> level.setBlockAndUpdate(placed, Blocks.STONE.defaultBlockState())),
                BlockEvent.NeighborNotifyEvent.class, e -> e.getPos().equals(placed) && e.getLevel() == level);
        BlockPos fluid = helper.absolutePos(new BlockPos(3, 1, 1));
        require(during(() -> level.setBlockAndUpdate(fluid, Blocks.WATER.defaultBlockState())),
                BlockEvent.NeighborNotifyEvent.class, e -> e.getPos().equals(fluid));
        level.setBlockAndUpdate(fluid, Blocks.AIR.defaultBlockState());

        BlockPos piston = helper.absolutePos(new BlockPos(5, 1, 1));
        level.setBlockAndUpdate(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
        List<Event> events = new ArrayList<>();
        recorded = events;
        level.setBlockAndUpdate(piston.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.runAfterDelay(3, () -> {
            recorded = null;
            require(events, PistonEvent.class, e -> e.getPos().equals(piston) && e.getFaceOffsetPos().equals(piston.above()));

            var at = placed.getCenter();
            require(during(() -> level.explode(null, at.x, at.y + 1, at.z, 2, Level.ExplosionInteraction.BLOCK)),
                    ExplosionEvent.Detonate.class, e -> e.getAffectedBlocks().contains(placed));
            require(during(() -> level.playSound(null, placed, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1, 1)),
                    PlayLevelSoundEvent.AtPosition.class, e -> e.getSound().value() == SoundEvents.BELL_BLOCK);
            Cow cow = helper.spawn(EntityType.COW, 2, 1, 6);
            require(during(() -> level.playSound(null, cow, SoundEvents.COW_HURT, SoundSource.NEUTRAL, 1, 1)),
                    PlayLevelSoundEvent.AtEntity.class, e -> e.getEntity() == cow);

            Arrow arrow = new Arrow(level, at.x + 3, at.y + 1.5, at.z + 4, new ItemStack(Items.ARROW), null);
            arrow.setDeltaMovement(0, -1.5, 0);
            require(during(() -> {
                level.addFreshEntity(arrow);
                for (int i = 0; i < 5; i++) arrow.tick();
            }), ProjectileImpactEvent.class, e -> e.getProjectile() == arrow);
            arrow.discard();
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "platform:mob_breaking", timeoutTicks = 200)
    public void mobsBreakingBlocks(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        // Doors
        BlockPos door = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlock(door, Blocks.OAK_DOOR.defaultBlockState(), 2);
        level.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 2, 1, 2);
        zombie.setNoAi(true);
        zombie.setOnGround(true);
        zombie.horizontalCollision = true;
        GroundPathNavigation navigation = (GroundPathNavigation) zombie.getNavigation();
        navigation.setCanOpenDoors(true);
        navigation.moveTo(navigation.createPath(helper.absolutePos(new BlockPos(6, 1, 2)), 0), 1);
        require(during(() -> new BreakDoorGoal(zombie, difficulty -> true).canUse()), LivingDestroyBlockEvent.class,
                e -> e.getEntity() == zombie);
        // Turtle eggs
        BlockPos egg = helper.absolutePos(new BlockPos(5, 1, 5));
        level.setBlock(egg, Blocks.TURTLE_EGG.defaultBlockState(), 2);
        RemoveBlockGoal remove = new RemoveBlockGoal(Blocks.TURTLE_EGG, zombie, 1, 3);
        require(during(() -> {
            for (int i = 0; i < 400 && !remove.canUse(); i++) { }
        }), LivingDestroyBlockEvent.class, e -> e.getPos().equals(egg));
        // The dragon flying through blocks
        BlockPos wall = helper.absolutePos(new BlockPos(6, 3, 6));
        level.setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
        EnderDragon dragon = EntityType.ENDER_DRAGON.create(level);
        dragon.setPos(wall.getCenter());
        require(during(() -> {
            try {
                var check = EnderDragon.class.getDeclaredMethod("checkWalls", AABB.class);
                check.setAccessible(true);
                check.invoke(dragon, new AABB(wall));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }), LivingDestroyBlockEvent.class, e -> e.getEntity() == dragon && e.getPos().equals(wall));
        // The wither, at the end of the wait that starts when it is hurt; a full wait would let it fly off
        WitherBoss wither = helper.spawn(EntityType.WITHER, 3, 1, 6);
        level.setBlock(wither.blockPosition().above(), Blocks.STONE.defaultBlockState(), 2);
        try {
            var wait = WitherBoss.class.getDeclaredField("destroyBlocksTick");
            wait.setAccessible(true);
            wait.setInt(wither, 1);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        List<Event> events = new ArrayList<>();
        recorded = events;
        helper.runAfterDelay(5, () -> {
            recorded = null;
            wither.discard();
            require(events, LivingDestroyBlockEvent.class, e -> e.getEntity() == wither);
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "platform:players", timeoutTicks = 200)
    public void players(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        var list = level.getServer().getPlayerList();
        Cow cow = helper.spawn(EntityType.COW, 4, 1, 4);
        cow.setNoAi(true);
        List<Event> events = new ArrayList<>();
        recorded = events;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        require(events, PlayerEvent.PlayerLoggedInEvent.class, e -> e.getEntity() == player);
        player.teleportTo(cow.getX() + 1, cow.getY(), cow.getZ());
        list.getServer().getLevel(level.dimension()).getChunkSource().move(player);
        helper.runAfterDelay(5, () -> {
            recorded = null;
            require(events, PlayerEvent.StartTracking.class, e -> e.getEntity() == player && e.getTarget() == cow);

            List<Event> tick = during(player::doTick);
            require(tick, PlayerTickEvent.Pre.class, e -> e.getEntity() == player);
            require(tick, PlayerTickEvent.Post.class, e -> e.getEntity() == player);
            require(during(() -> player.interactOn(cow, InteractionHand.MAIN_HAND)), PlayerInteractEvent.EntityInteract.class,
                    e -> e.getEntity() == player && e.getTarget() == cow);
            ItemStack stick = new ItemStack(Items.STICK);
            player.setItemInHand(InteractionHand.MAIN_HAND, stick);
            require(during(() -> player.gameMode.useItem(player, level, stick, InteractionHand.MAIN_HAND)),
                    PlayerInteractEvent.RightClickItem.class, e -> e.getEntity() == player && e.getItemStack().is(Items.STICK));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BlockPos block = helper.absolutePos(new BlockPos(1, 0, 1));
            require(during(() -> player.gameMode.destroyBlock(block)), BlockEvent.BreakEvent.class, e -> e.getPos().equals(block));

            List<Event> gone = new ArrayList<>();
            recorded = gone;
            cow.discard();
            helper.runAfterDelay(3, () -> {
                recorded = null;
                require(gone, PlayerEvent.StopTracking.class, e -> e.getEntity() == player && e.getTarget() == cow);

                List<Event> death = during(() -> player.hurt(level.damageSources().fellOutOfWorld(), 1000));
                require(death, LivingDamageEvent.Pre.class, e -> e.getEntity() == player);
                require(death, LivingDeathEvent.class, e -> e.getEntity() == player);
                ServerPlayer[] back = new ServerPlayer[1];
                List<Event> respawn = during(() -> back[0] = list.respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED));
                require(respawn, PlayerEvent.Clone.class, e -> e.getEntity() == back[0] && e.getOriginal() == player && e.isWasDeath());
                require(respawn, PlayerEvent.PlayerRespawnEvent.class, e -> e.getEntity() == back[0]);
                require(during(() -> list.remove(back[0])), PlayerEvent.PlayerLoggedOutEvent.class, e -> e.getEntity() == back[0]);
                helper.succeed();
            });
        });
    }
}
