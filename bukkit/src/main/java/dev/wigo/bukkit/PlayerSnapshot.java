package dev.wigo.bukkit;
import java.util.*;

/** Read on the player's owning thread, then safely published to the relay. */
@com.github.bsideup.jabel.Desugar
public record PlayerSnapshot(UUID id,String name,UUID world,double x,double y,double z,float yaw,
        boolean spectator,boolean invisible,boolean sleeping,long capturedAt,Set<UUID> visible) {
    public PlayerSnapshot {if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||!Float.isFinite(yaw))throw new IllegalArgumentException("Player position");}
    /** Without visibility data, for servers and tests that hide nobody. */
    public PlayerSnapshot(UUID id,String name,UUID world,double x,double y,double z,float yaw,boolean spectator,boolean invisible,boolean sleeping,long capturedAt){this(id,name,world,x,y,z,yaw,spectator,invisible,sleeping,capturedAt,null);}
    /** Vanish plugins hide players through Bukkit. Anyone not yet checked counts as hidden. */
    public boolean canSee(UUID other){return visible==null||visible.contains(other);}
    public double distanceSquared(PlayerSnapshot other){double dx=x-other.x,dy=y-other.y,dz=z-other.z;return dx*dx+dy*dy+dz*dz;}
}
