package dev.wigo.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Which of the received panels this player wants to see, and which of them need drawing now. */
public final class PanelChoice {
    public static final int MAX_PANELS=8;
    private static Set<UUID> allowed;
    private PanelChoice() {}

    /** Chooses the nearest panels once per client tick. */
    static void tick(Minecraft mc) {
        if(mc.level==null||mc.player==null||Settings.maxPanels>=MAX_PANELS&&!Settings.hidesAnyone()) {allowed=null;return;}
        List<UUID> owners=new ArrayList<>();Map<UUID,Double> distances=new HashMap<>();
        for(RemoteMenu menu:WigoClient.menus.values()) {
            var actor=mc.level.getPlayerByUUID(menu.owner);
            if(actor==null||!menu.state.ready||PanelRenderer.unwanted(menu)||Settings.hides(menu.owner,actor.getScoreboardName()))continue;
            owners.add(menu.owner);distances.put(menu.owner,actor.distanceToSqr(mc.player));
            // Smooth mode also receives panels seen from their hidden side. They must not take a visible panel's place.
            if(PanelRenderer.cameraOpacity(menu,actor,mc.gameRenderer.getGameRenderState().levelRenderState.cameraRenderState)<=0)distances.merge(menu.owner,1e12,Double::sum);
        }
        owners.sort(Comparator.comparingDouble(distances::get));
        allowed=new HashSet<>(owners.subList(0,Math.min(owners.size(),Settings.maxPanels)));
    }
    static boolean allows(UUID owner) {return allowed==null||allowed.contains(owner);}

    /** False only when the whole panel is certainly out of range or behind a first-person camera. */
    static boolean needsDrawing(Minecraft mc,RemoteMenu menu,Entity actor) {
        if(actor.distanceToSqr(mc.player)>Math.pow(menu.state.distance+1,2))return false;
        Entity camera=mc.getCameraEntity();
        // In bed the camera follows the bed, not the player's own view.
        if(camera==null||mc.player.isSleeping()||!mc.options.getCameraType().isFirstPerson())return true;
        var look=camera.getViewVector(1);
        double ahead=(actor.getX()-camera.getX())*look.x+(actor.getY()-camera.getY())*look.y+(actor.getZ()-camera.getZ())*look.z;
        return ahead>-reach(menu.state.width(),menu.state.height(),Settings.size,Settings.panelOffset);
    }
    /** Panel half-diagonal, its offset from the owner's feet, eye height, and movement between ticks. */
    static double reach(int width,int height,int size,int offset) {
        return Math.hypot(width,height)/2*1.6/176*size/100+Math.abs(offset)/100.0+7;
    }
}
