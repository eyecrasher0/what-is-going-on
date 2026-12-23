package dev.wigo.bukkit;
import java.util.UUID;

/** Read on the player's owning thread, then safely published to the relay. */
@com.github.bsideup.jabel.Desugar
public record PlayerSnapshot(UUID id,String name,UUID world,double x,double y,double z,float yaw,
        boolean spectator,boolean invisible,boolean sleeping,long capturedAt) {
    public PlayerSnapshot {if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||!Float.isFinite(yaw))throw new IllegalArgumentException("Player position");}
    public double distanceSquared(PlayerSnapshot other){double dx=x-other.x,dy=y-other.y,dz=z-other.z;return dx*dx+dy*dy+dz*dz;}
}
