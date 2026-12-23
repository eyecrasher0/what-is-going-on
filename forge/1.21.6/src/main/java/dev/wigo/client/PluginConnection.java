package dev.wigo.client;
import com.google.gson.*;
import dev.wigo.platform.Platform;
import dev.wigo.protocol.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.ForgePayload;

import java.util.function.Consumer;
/** Optional Bukkit-family transport, discovered once without requiring a modded server. */
public final class PluginConnection {
    private static boolean active;
    private PluginConnection(){}
    public static boolean active(){return active;}
    public static void activate(){active=true;incompatible=false;}
    public static void reset(){active=false;incompatible=false;}
    private static boolean incompatible;
    /** The plugin answered, but it uses another protocol version. */
    public static void refuse(){incompatible=true;}
    public static boolean incompatible(){return incompatible;}
    public static boolean probe(Wire.Gui payload){return payload.json().contains("\"op\":\"plugin_probe\"");}
    public static void discover(){
        var connection=Minecraft.getInstance().getConnection();if(connection==null)return;
        JsonObject hello=NetworkControl.hello();hello.addProperty("op","plugin_probe");
        Platform.get().send(Wire.Gui.legacy(hello.toString()));
    }
    public static void send(Wire.Activity payload) {
        send(payload.type().id(), payload.payload()::write);
    }

    public static void send(Wire.Gui payload) {
        send(payload.type().id(), payload.payload()::write);
    }

    private static void send(ResourceLocation id, Consumer<FriendlyByteBuf> encoder) {
        var connection=Minecraft.getInstance().getConnection();
        if(connection!=null) connection.send(new ServerboundCustomPayloadPacket(ForgePayload.create(id,encoder)));
    }
}
