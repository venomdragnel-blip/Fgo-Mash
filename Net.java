package ua.mod.aegis;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;

public class Net {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AegisMod.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** Клієнт -> сервер: гравець натиснув F. */
    public record Request() {}
    /** Сервер -> клієнти: ульта почалася. */
    public record Start(int entityId) {}

    public static void register() {
        CHANNEL.registerMessage(0, Request.class, (m, b) -> {}, b -> new Request(), (m, ctx) -> {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) Ultimate.tryStart(p);
            });
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(1, Start.class,
                (Start m, FriendlyByteBuf b) -> b.writeInt(m.entityId()),
                b -> new Start(b.readInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ua.mod.aegis.client.ClientEvents.start(m.entityId())));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void broadcast(ServerPlayer p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Start(p.getId()));
    }
}
