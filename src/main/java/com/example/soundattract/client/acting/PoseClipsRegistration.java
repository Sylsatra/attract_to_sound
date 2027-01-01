package com.example.soundattract.client.acting;

import com.example.soundattract.SoundAttractMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

@Environment(EnvType.CLIENT)
public final class PoseClipsRegistration {
    private PoseClipsRegistration() {}

    public static void register() {
        PoseClips clips = new PoseClips();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "pose_clips");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                clips.onResourceManagerReload(manager);
            }
        });
    }
}
