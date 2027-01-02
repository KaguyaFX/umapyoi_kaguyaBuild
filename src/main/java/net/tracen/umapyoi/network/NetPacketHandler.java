package net.tracen.umapyoi.network;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.CupActionPayload;
import net.tracen.umapyoi.race.CupHistoryPayload;
import net.tracen.umapyoi.race.CupViewPayload;
import net.tracen.umapyoi.race.RaceAccountPayload;
import net.tracen.umapyoi.race.RaceBetPayload;
import net.tracen.umapyoi.race.RaceCoursePayload;
import net.tracen.umapyoi.race.RaceDetailPayload;
import net.tracen.umapyoi.race.RaceDetailRequestPayload;
import net.tracen.umapyoi.race.RaceLivePayload;
import net.tracen.umapyoi.race.RacePlatePayload;
import net.tracen.umapyoi.race.RaceSayPayload;
import net.tracen.umapyoi.race.RaceTalkPayload;
import net.tracen.umapyoi.race.RaceStartPayload;
import net.tracen.umapyoi.race.RaceCardPayload;
import net.tracen.umapyoi.race.RaceJoinPayload;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.race.RaceOddsPayload;
import net.tracen.umapyoi.race.RaceGatePayload;
import net.tracen.umapyoi.race.RaceNoticePayload;
import net.tracen.umapyoi.race.RacePlayerSkillPayload;
import net.tracen.umapyoi.race.RaceEffectsPayload;
import net.tracen.umapyoi.race.RaceSkillPayload;
import net.tracen.umapyoi.race.RaceStatePayload;

@EventBusSubscriber(modid = Umapyoi.MODID, bus = EventBusSubscriber.Bus.MOD)
public class NetPacketHandler {
	public static final String PROTOCOL_VERSION = "1.3";

	@SubscribeEvent
	public static void onNetworkRegistry(final RegisterPayloadHandlersEvent event) {
		final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(
                         UseSkillPacket.TYPE,
                         UseSkillPacket.STREAM_CODEC,
                         UseSkillPacket::handle
                 )
                 .playToServer(
                         RaceStartPayload.TYPE,
                         RaceStartPayload.STREAM_CODEC,
                         RaceStartPayload::handle
                 )
                 .playToServer(
                         SelectSkillPacket.TYPE,
                         SelectSkillPacket.STREAM_CODEC,
                         SelectSkillPacket::handle
                 )
                 .playToServer(
                         SetupResultPacket.TYPE,
                         SetupResultPacket.STREAM_CODEC,
                         SetupResultPacket::handle
                 )
                 .playToServer(
                         CustomRacePacket.TYPE,
                         CustomRacePacket.STREAM_CODEC,
                         CustomRacePacket::handle
                 )
                 .playToServer(
                         CustomSkillPacket.TYPE,
                         CustomSkillPacket.STREAM_CODEC,
                         CustomSkillPacket::handle
                 )
                 .playToServer(
                         EmptyResultPacket.TYPE,
                         EmptyResultPacket.STREAM_CODEC,
                         EmptyResultPacket::handle
                 )
                 .playToClient(
                         RaceStatePayload.TYPE,
                         RaceStatePayload.STREAM_CODEC,
                         RaceStatePayload::handle
                 )
                 .playToClient(
                         net.tracen.umapyoi.race.RaceDebugPayload.TYPE,
                         net.tracen.umapyoi.race.RaceDebugPayload.STREAM_CODEC,
                         net.tracen.umapyoi.race.RaceDebugPayload::handle
                 )
                 .playToClient(
                         RaceGatePayload.TYPE,
                         RaceGatePayload.STREAM_CODEC,
                         RaceGatePayload::handle
                 )
                 .playToClient(
                         RaceCoursePayload.TYPE,
                         RaceCoursePayload.STREAM_CODEC,
                         RaceCoursePayload::handle
                 )
                 .playToClient(
                         RaceNoticePayload.TYPE,
                         RaceNoticePayload.STREAM_CODEC,
                         RaceNoticePayload::handle
                 )
                 .playToClient(
                         RacePlayerSkillPayload.TYPE,
                         RacePlayerSkillPayload.STREAM_CODEC,
                         RacePlayerSkillPayload::handle
                 )
                 .playToClient(
                         RaceSkillPayload.TYPE,
                         RaceSkillPayload.STREAM_CODEC,
                         RaceSkillPayload::handle
                 )
                 .playToClient(
                         RaceEffectsPayload.TYPE,
                         RaceEffectsPayload.STREAM_CODEC,
                         RaceEffectsPayload::handle
                 )
                 .playToClient(
                         RaceMeetingPayload.TYPE,
                         RaceMeetingPayload.STREAM_CODEC,
                         RaceMeetingPayload::handle
                 )
                 .playToServer(
                         CupActionPayload.TYPE,
                         CupActionPayload.STREAM_CODEC,
                         CupActionPayload::handle
                 )
                 .playToClient(
                         CupViewPayload.TYPE,
                         CupViewPayload.STREAM_CODEC,
                         CupViewPayload::handle
                 )
                 .playToClient(
                         CupHistoryPayload.TYPE,
                         CupHistoryPayload.STREAM_CODEC,
                         CupHistoryPayload::handle
                 )
                 .playToServer(
                         RaceDetailRequestPayload.TYPE,
                         RaceDetailRequestPayload.STREAM_CODEC,
                         RaceDetailRequestPayload::handle
                 )
                 .playToClient(
                         RaceDetailPayload.TYPE,
                         RaceDetailPayload.STREAM_CODEC,
                         RaceDetailPayload::handle
                 )
                 .playToClient(
                         net.tracen.umapyoi.race.RaceFinishPayload.TYPE,
                         net.tracen.umapyoi.race.RaceFinishPayload.STREAM_CODEC,
                         net.tracen.umapyoi.race.RaceFinishPayload::handle
                 )
                 .playToClient(
                         RaceCardPayload.TYPE,
                         RaceCardPayload.STREAM_CODEC,
                         RaceCardPayload::handle
                 )
                 .playBidirectional(
                         RaceJoinPayload.TYPE,
                         RaceJoinPayload.STREAM_CODEC,
                         new net.neoforged.neoforge.network.handling.DirectionalPayloadHandler<>(RaceJoinPayload::handleClient, RaceJoinPayload::handleServer)
                 )
                 .playToClient(
                         RacePlatePayload.TYPE,
                         RacePlatePayload.STREAM_CODEC,
                         RacePlatePayload::handle
                 )
                 .playToClient(
                         RaceSayPayload.TYPE,
                         RaceSayPayload.STREAM_CODEC,
                         RaceSayPayload::handle
                 )
                 .playToClient(
                         RaceTalkPayload.TYPE,
                         RaceTalkPayload.STREAM_CODEC,
                         RaceSayPayload::handle
                 )
                 .playToClient(
                         RaceLivePayload.TYPE,
                         RaceLivePayload.STREAM_CODEC,
                         RaceLivePayload::handle
                 )
                 .playToClient(
                         RaceAccountPayload.TYPE,
                         RaceAccountPayload.STREAM_CODEC,
                         RaceAccountPayload::handle
                 )
                 .playToClient(
                         RaceOddsPayload.TYPE,
                         RaceOddsPayload.STREAM_CODEC,
                         RaceOddsPayload::handle
                 )
                 .playToServer(
                         RaceBetPayload.TYPE,
                         RaceBetPayload.STREAM_CODEC,
                         RaceBetPayload::handle
                 );
    }
}
