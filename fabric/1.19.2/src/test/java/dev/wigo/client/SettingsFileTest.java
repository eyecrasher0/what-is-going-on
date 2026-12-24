package dev.wigo.client;

import com.google.gson.*;
import dev.wigo.config.*;
import dev.wigo.platform.Platform;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** A damaged or old settings file must never make menus more visible. */
public final class SettingsFileTest {
    private static int checks;
    public static void run() {
        try {
            Path dir=Files.createTempDirectory("wigo-settings"),file=dir.resolve("wigo.json"),backup=dir.resolve("wigo.json.bak"),broken=dir.resolve("wigo.json.broken");
            // A dynamic proxy would initialize Minecraft's player classes before the game has started.
            Platform.install(new Platform.Bindings() {
                public boolean canSend(net.minecraft.server.level.ServerPlayer player) {return false;}
                public void send(net.minecraft.server.level.ServerPlayer player,dev.wigo.protocol.Wire.State payload) {}
                public boolean canSendActivity() {return false;}
                public boolean canSendGui() {return false;}
                public void send(dev.wigo.protocol.Wire.Activity payload) {}
                public void send(dev.wigo.protocol.Wire.Gui payload) {}
                public Path configDirectory() {return dir;}
                public boolean isModLoaded(String id) {return false;}
            });
            Settings.load();
            check(Settings.sharing()&&!Settings.recovered&&!Files.exists(file),"A first start is not a recovery");
            for(String id:MenuCatalog.PRIVATE)check(MenuCatalog.known(id)&&!Settings.menuEnabled(id),"Private by default: "+id);
            check(Settings.menuEnabled(MenuCatalog.ENDER_CHEST)&&Settings.menuEnabled(MenuCatalog.CHAT),"Ordinary menus stay shared");
            Settings.share=false;Settings.maxPanels=3;Settings.hidePlayer(new SharingRules.PlayerRef("Noisy",null));
            Settings.addPlayer(SharingRules.Mode.BLACKLIST,new SharingRules.PlayerRef("Stranger",null));
            check(text(file).equals(text(backup)),"The backup always holds the latest choices");
            for(String damage:new String[]{"","{","null","[]","{\"share\":true,\"sharing\":{\"mode\":\"NOPE\"}}"}) {
                write(file,damage);Settings.share=true;Settings.load();
                check(!Settings.share&&!Settings.recovered&&Settings.maxPanels==3&&Settings.hides(UUID.randomUUID(),"nOISY")
                        &&Settings.players(SharingRules.Mode.BLACKLIST).size()==1,"Restored from the backup after: "+damage);
                check(text(broken).equals(damage)&&text(file).equals(text(backup)),"The damaged file is kept and replaced");
            }
            Files.delete(file);Settings.share=true;Settings.load();
            check(!Settings.share&&!Settings.recovered&&text(file).equals(text(backup)),"A lost file is restored from the backup");
            write(file,"{");write(backup,"{");Settings.share=true;Settings.load();
            check(!Settings.sharing()&&Settings.recovered,"Without a usable backup sharing is paused");
            Settings.recovered=false;Settings.load();
            check(!Settings.sharing()&&!Settings.recovered,"The pause survives a restart");

            JsonObject old=Settings.json();old.remove("privateMenus");old.addProperty("share",true);
            JsonObject rules=old.getAsJsonObject("sharing");JsonArray disabled=new JsonArray();disabled.add("minecraft:loom");disabled.add("future:menu");rules.add("disabled",disabled);
            write(file,old.toString());Settings.load();
            check(Settings.sharing()&&!Settings.menuEnabled("minecraft:loom")&&!Settings.menuEnabled("minecraft:friends"),"An old file keeps its choices and gains private screens; unknown menus are ignored");
            Settings.toggleMenu("minecraft:friends");Settings.load();
            check(Settings.menuEnabled("minecraft:friends"),"A private screen that was enabled on purpose stays enabled");
            Settings.resetMyMenus();check(!Settings.menuEnabled("minecraft:friends"),"Reset returns to the private defaults");
            Settings.notifiedUpdate="9.9.9";Settings.save();Settings.notifiedUpdate="";Settings.load();check(Settings.notifiedUpdate.equals("9.9.9"),"An update is announced once");
            Settings.resetOtherMenus();check(Settings.maxPanels==PanelChoice.MAX_PANELS&&!Settings.hidesAnyone(),"Reset shows every panel again");
            UUID id=UUID.randomUUID();check(Settings.hidePlayer(new SharingRules.PlayerRef("One",id))&&!Settings.hidePlayer(new SharingRules.PlayerRef("One",id)),"No duplicates");
            check(Settings.hides(id,"Renamed")&&!Settings.hides(UUID.randomUUID(),"One"),"A saved UUID survives renaming and does not match a copied name");
            check(PanelChoice.reach(176,166,100,0)>PanelChoice.reach(176,166,50,0)&&PanelChoice.reach(176,166,50,0)>=7,"Drawing margin grows with the panel");
            for(Path left:new Path[]{file,backup,broken})Files.deleteIfExists(left);Files.delete(dir);
            System.out.println("WIGO settings file: "+checks+" checks passed; backup, recovery, private defaults and hidden players");
        } catch(java.io.IOException failure) {throw new AssertionError(failure);}
    }
    private static String text(Path file) throws java.io.IOException {return new String(Files.readAllBytes(file),StandardCharsets.UTF_8);}
    private static void write(Path file,String text) throws java.io.IOException {Files.write(file,text.getBytes(StandardCharsets.UTF_8));}
    private static void check(boolean pass,String name) {checks++;if(!pass)throw new AssertionError(name);}
}
