package dev.wigo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wigo.protocol.NetworkSessions;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;

/** Fabric resolves typed payloads after PacketDecoder, while the packet is being handled. */
@Mixin(Connection.class)
public abstract class ConnectionReceiveMixin {
    @WrapMethod(method="channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V")
    private void wigoReceive(ChannelHandlerContext context,Packet<?> packet,Operation<Void> original) {
        try(var scope=NetworkSessions.scope(NetworkSessions.peer(context.channel()))) {original.call(context,packet);}
    }
}
