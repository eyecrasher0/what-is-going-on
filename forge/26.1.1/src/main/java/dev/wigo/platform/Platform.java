package dev.wigo.platform;

import dev.wigo.protocol.Wire;
import net.minecraft.server.level.ServerPlayer;
import java.nio.file.Path;

/** Loader services used by the menu code; each distribution installs one implementation. */
public final class Platform {
    private static Bindings bindings;
    private Platform() {}
    public static void install(Bindings value) {
        bindings=new Bindings(){
            public boolean canSend(ServerPlayer player){return value.canSend(player);}
            public void send(ServerPlayer player,Wire.State payload){value.send(player,payload);}
            public boolean canSendActivity(){return dev.wigo.client.PluginConnection.active()||value.canSendActivity();}
            public boolean canSendGui(){return dev.wigo.client.PluginConnection.active()||value.canSendGui();}
            public void send(Wire.Activity payload){if(dev.wigo.client.PluginConnection.active()){dev.wigo.client.PluginConnection.send(payload);}else value.send(payload);}
            public void send(Wire.Gui payload){if(dev.wigo.client.PluginConnection.active()||dev.wigo.client.PluginConnection.probe(payload)){dev.wigo.client.PluginConnection.send(payload);}else value.send(payload);}
            public Path configDirectory(){return value.configDirectory();}
            public boolean isModLoaded(String id){return value.isModLoaded(id);}
        };
    }
    public static Bindings get() {
        if(bindings==null) throw new IllegalStateException("WIGO platform not initialized");
        return bindings;
    }
    public interface Bindings {
        boolean canSend(ServerPlayer player);
        void send(ServerPlayer player,Wire.State payload);
        boolean canSendActivity();
        boolean canSendGui();
        void send(Wire.Activity payload);
        void send(Wire.Gui payload);
        Path configDirectory();
        boolean isModLoaded(String id);
    }
}
