package dev.wigo.client;

import net.minecraft.client.Minecraft;

/** Local chat lines for this player only. Nothing here is sent to the server. */
final class Notices {
    private static boolean recoveryShown;
    private Notices() {}
    static void tick(Minecraft mc) {
        if(Settings.recovered&&!recoveryShown) {recoveryShown=true;show(mc,"wigo.notice.recovered");}
        if(!Settings.introShown&&Settings.sharing()) {Settings.introShown=true;Settings.save();show(mc,"wigo.notice.intro");}
    }
    private static void show(Minecraft mc,String key) {
        mc.player.displayClientMessage(new net.minecraft.util.text.TranslationTextComponent(key),false);
    }
}
