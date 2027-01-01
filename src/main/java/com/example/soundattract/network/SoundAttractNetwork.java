package com.example.soundattract.network;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.platform.network.SimpleChannel;
import net.minecraft.resources.ResourceLocation;

public class SoundAttractNetwork {
    /** Increment on message format changes. */
    private static final int PROTOCOL_VERSION = 4;

    public static SimpleChannel INSTANCE;

    public static void register() {
        SimpleChannel channel = new SimpleChannel(new ResourceLocation(SoundAttractMod.MOD_ID, "network_v" + PROTOCOL_VERSION));
        int id = 0;
        channel.message(SoundMessage.class, id++, SoundMessage::encode, SoundMessage::decode, SoundMessage::handle);
        channel.message(CamoSyncMessage.class, id++, CamoSyncMessage::encode, CamoSyncMessage::decode, CamoSyncMessage::handle);
        channel.message(PacketCamoRemoval.class, id++, PacketCamoRemoval::toBytes, PacketCamoRemoval::new, PacketCamoRemoval::handle);
        channel.message(AwarenessSnapshotMessage.class, id++, AwarenessSnapshotMessage::encode, AwarenessSnapshotMessage::decode, AwarenessSnapshotMessage::handle);
        channel.message(FromTheFogEquipmentMarkerMessage.class, id++, FromTheFogEquipmentMarkerMessage::encode, FromTheFogEquipmentMarkerMessage::decode, FromTheFogEquipmentMarkerMessage::handle);
        channel.message(PilePoseMessage.class, id++, PilePoseMessage::encode, PilePoseMessage::decode, PilePoseMessage::handle);
        channel.message(MobMoodMessage.class, id++, MobMoodMessage::encode, MobMoodMessage::decode, MobMoodMessage::handle);
        channel.listenOnServer();
        INSTANCE = channel;
    }
}
