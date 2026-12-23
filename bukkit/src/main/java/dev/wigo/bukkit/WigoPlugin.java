package dev.wigo.bukkit;
import dev.wigo.config.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffectType;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/** Bukkit-family adapter. All Player API access runs on that player's owning scheduler. */
public final class WigoPlugin extends JavaPlugin implements Listener,PluginMessageListener {
    private static final List<String> INPUT=dev.wigo.compat.Java8.list("wigo:activity_v4","wigo:gui_v4");
    private final Map<UUID,Mailbox> mailboxes=new ConcurrentHashMap<>();
    private final Queue<Runnable> inbox=new ConcurrentLinkedQueue<>();private final AtomicInteger queued=new AtomicInteger();
    private ScheduledExecutorService worker;private RelayEngine relay;private boolean folia;private int checks;
    private volatile MenuConfig policy=MenuConfig.defaults();private long fileStamp=-1,fileSize=-1;
    @Override public void onEnable(){
        try{Class.forName("io.papermc.paper.threadedregions.RegionizedServer");folia=true;}catch(ClassNotFoundException regular){folia=false;}
        try{Files.createDirectories(getDataFolder().toPath());MenuConfig.createIfMissing(configPath());MenuConfig.addNewMenus(configPath());policy=MenuConfig.read(configPath());}catch(Exception e){getLogger().severe("Cannot load WIGO configuration: "+e.getMessage());getServer().getPluginManager().disablePlugin(this);return;}
        relay=new RelayEngine(out->{Mailbox box=mailboxes.get(out.player());if(box!=null){int size=box.bytes.addAndGet(out.bytes().length);if(size<=2*1024*1024)box.outgoing.add(out.bytes());else{box.bytes.addAndGet(-out.bytes().length);box.failure="WIGO could not keep up with menu updates. Please reconnect.";}}});relay.policy(policy);
        for(String channel:INPUT)getServer().getMessenger().registerIncomingPluginChannel(this,channel,this);
        getServer().getMessenger().registerOutgoingPluginChannel(this,"wigo:menu_v4");getServer().getPluginManager().registerEvents(this,this);
        worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"WIGO plugin relay");t.setDaemon(true);return t;});
        worker.scheduleAtFixedRate(this::relayTick,0,50,TimeUnit.MILLISECONDS);
        for(Player player:getServer().getOnlinePlayers())start(player);
        getLogger().info("WIGO ready on "+getServer().getName()+"; clients without WIGO are "+(policy.allowClientsWithoutMod()?"allowed":"required to install WIGO"));
    }
    private Path configPath(){return getDataFolder().toPath().resolve(MenuConfig.FILE_NAME);}
    private void relayTick(){
        try{for(int i=0;i<4096;i++){Runnable work=inbox.poll();if(work==null)break;queued.decrementAndGet();work.run();}
            if(++checks%100==0){try{long modified=Files.getLastModifiedTime(configPath()).toMillis(),size=Files.size(configPath());if(modified!=fileStamp||size!=fileSize){MenuConfig next=MenuConfig.read(configPath());policy=next;relay.policy(next);fileStamp=modified;fileSize=size;}}catch(Exception invalid){getLogger().warning("Invalid WIGO config; keeping last valid rules: "+invalid.getMessage());}}
            relay.tick(System.currentTimeMillis());
            for(var entry:mailboxes.entrySet())entry.getValue().confirmed=relay.connected(entry.getKey());
        }catch(RuntimeException failure){getLogger().warning("WIGO relay recovered from an invalid update: "+failure.getMessage());}
    }
    private boolean enqueue(Runnable work){if(queued.incrementAndGet()>4096){queued.decrementAndGet();return false;}inbox.add(work);return true;}
    @EventHandler public void join(PlayerJoinEvent event){start(event.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent event){UUID id=event.getPlayer().getUniqueId();Mailbox old=mailboxes.remove(id);if(old!=null)old.retired=true;enqueue(()->relay.disconnect(id));}
    private void start(Player player){
        UUID id=player.getUniqueId();Mailbox box=mailboxes.computeIfAbsent(id,ignored->new Mailbox());if(!box.started.compareAndSet(false,true))return;
        Runnable pulse=()->{
            if(box.retired||!isEnabled()||!player.isOnline())return;
            if(box.failure!=null){player.kickPlayer(box.failure);return;}
            Location pos=player.getLocation();PlayerSnapshot snap=new PlayerSnapshot(id,player.getName(),player.getWorld().getUID(),pos.getX(),pos.getY(),pos.getZ(),pos.getYaw(),player.getGameMode()==GameMode.SPECTATOR,player.hasPotionEffect(PotionEffectType.INVISIBILITY),player.isSleeping(),System.currentTimeMillis());
            enqueue(()->relay.snapshot(snap));
            for(int i=0;i<64;i++){byte[] data=box.outgoing.poll();if(data==null)break;box.bytes.addAndGet(-data.length);player.sendPluginMessage(this,"wigo:menu_v4",data);}
            if(!policy.allowClientsWithoutMod()&&!box.confirmed&&System.nanoTime()-box.joinedAt>10_000_000_000L)player.kickPlayer("This server requires WIGO on your client. Install WIGO for your Minecraft version and reconnect.");
        };
        if(folia){
            try{
                Object scheduler=Player.class.getMethod("getScheduler").invoke(player);
                Class<?> api=Class.forName("io.papermc.paper.threadedregions.scheduler.EntityScheduler");
                Consumer<Object> action=task->pulse.run();Runnable retired=()->{box.retired=true;mailboxes.remove(id,box);enqueue(()->relay.disconnect(id));};
                api.getMethod("runAtFixedRate",org.bukkit.plugin.Plugin.class,Consumer.class,Runnable.class,long.class,long.class).invoke(scheduler,this,action,retired,1L,1L);
            }catch(ReflectiveOperationException failure){box.retired=true;mailboxes.remove(id,box);getLogger().severe("Folia entity scheduler unavailable: "+failure);getServer().getPluginManager().disablePlugin(this);}
        }else getServer().getScheduler().runTaskTimer(this,task->{if(box.retired||!player.isOnline()){task.cancel();return;}pulse.run();},1L,1L);
    }
    @Override public void onPluginMessageReceived(String channel,Player player,byte[] bytes){
        if(!INPUT.contains(channel)||bytes.length>49152)return;UUID id=player.getUniqueId();Mailbox box=mailboxes.computeIfAbsent(id,ignored->new Mailbox());if(box.retired)return;
        byte[] owned=bytes.clone();if(!enqueue(()->relay.receive(id,channel,owned)))box.failure="WIGO received too many pending menu updates. Please reconnect.";
    }
    @Override public void onDisable(){for(Mailbox box:mailboxes.values())box.retired=true;mailboxes.clear();if(worker!=null)worker.shutdownNow();inbox.clear();queued.set(0);getServer().getMessenger().unregisterIncomingPluginChannel(this);getServer().getMessenger().unregisterOutgoingPluginChannel(this);}
    private static final class Mailbox {final AtomicBoolean started=new AtomicBoolean();final long joinedAt=System.nanoTime();final Queue<byte[]> outgoing=new ConcurrentLinkedQueue<>();final AtomicInteger bytes=new AtomicInteger();volatile boolean confirmed,retired;volatile String failure;}
}
