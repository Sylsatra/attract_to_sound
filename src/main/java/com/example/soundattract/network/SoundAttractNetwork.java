package com.example.soundattract.network;

import com.example.soundattract.platform.network.event.RegisterPayloadHandlersEvent;
import com.example.soundattract.platform.network.registration.PayloadRegistrar;

public class SoundAttractNetwork {

    private static final String PROTOCOL_VERSION = "3";

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(SoundMessage.TYPE, SoundMessage.STREAM_CODEC, SoundMessage::handle);
        registrar.playToClient(CamoSyncMessage.TYPE, CamoSyncMessage.STREAM_CODEC, CamoSyncMessage::handle);
        registrar.playToServer(PacketCamoRemoval.TYPE, PacketCamoRemoval.STREAM_CODEC, PacketCamoRemoval::handle);
        registrar.playToClient(AwarenessSnapshotMessage.TYPE, AwarenessSnapshotMessage.STREAM_CODEC, AwarenessSnapshotMessage::handle);
        registrar.playToClient(FromTheFogEquipmentMarkerMessage.TYPE, FromTheFogEquipmentMarkerMessage.STREAM_CODEC,
                FromTheFogEquipmentMarkerMessage::handle);
        registrar.playToClient(PilePoseMessage.TYPE, PilePoseMessage.STREAM_CODEC, PilePoseMessage::handle);
        registrar.playToClient(MobMoodMessage.TYPE, MobMoodMessage.STREAM_CODEC, MobMoodMessage::handle);
    }
}
