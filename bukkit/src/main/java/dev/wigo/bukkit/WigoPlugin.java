package dev.wigo.bukkit;
import dev.wigo.config.*;
import org.bukkit.*;
import org.bukkit.command.*;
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
    private final Queue<Runnable> inbox=new ConcurrentLinkedQueue<>();
    private ScheduledExecutorService worker;private RelayEngine relay;private boolean folia;private int checks;
    private volatile MenuConfig policy=MenuConfig.defaults();private long fileStamp=-1,fileSize=-1;private volatile String configError="";
    @Override public void onEnable(){
        try{Class.forName("io.papermc.paper.threadedregions.RegionizedServer");folia=true;}catch(ClassNotFoundException regular){folia=false;}
        try{Files.createDirectories(getDataFolder().toPath());MenuConfig.createIfMissing(configPath());MenuConfig.addNewMenus(configPath());policy=MenuConfig.read(configPath());}catch(Exception e){getLogger().severe("Cannot load WIGO configuration: "+e.getMessage());getServer().getPluginManager().disablePlugin(this);return;}
        relay=new RelayEngine(out->{Mailbox box=mailboxes.get(out.player());if(box!=null){int size=box.bytes.addAndGet(out.bytes().length);if(size<=2*1024*1024)box.outgoing.add(out.bytes());else{box.bytes.addAndGet(-out.bytes().length);box.failure="WIGO could not keep up with menu updates. Please reconnect.";}}},text->getLogger().warning(text));relay.policy(policy);
        for(String channel:INPUT)getServer().getMessenger().registerIncomingPluginChannel(this,channel,this);
        getServer().getMessenger().registerOutgoingPluginChannel(this,"wigo:menu_v4");getServer().getPluginManager().registerEvents(this,this);
        worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"WIGO plugin relay");t.setDaemon(true);return t;});
        worker.scheduleAtFixedRate(this::relayTick,0,50,TimeUnit.MILLISECONDS);
        for(Player player:getServer().getOnlinePlayers())start(player);
        getLogger().info("WIGO ready on "+getServer().getName()+"; clients without WIGO are "+(policy.allowClientsWithoutMod()?"allowed":"required to install WIGO"));
    }
    private Path configPath(){return getDataFolder().toPath().resolve(MenuConfig.FILE_NAME);}
    private void relayTick(){
        // An uncaught error would silently cancel the repeating task.
        try{
            for(int i=0;i<4096;i++){Runnable work=inbox.poll();if(work==null)break;try{work.run();}catch(RuntimeException|StackOverflowError failure){report(failure);}}
            if(++checks%100==0)checkConfig();
            relay.tick(System.currentTimeMillis());
            for(var entry:mailboxes.entrySet()){Mailbox box=entry.getValue();box.confirmed=relay.connected(entry.getKey());box.incompatible=relay.incompatible(entry.getKey());}
        }catch(Throwable failure){report(failure);}
    }
    private long lastReport=System.nanoTime()-60_000_000_000L;
    private void report(Throwable failure){long now=System.nanoTime();if(now-lastReport<60_000_000_000L)return;lastReport=now;getLogger().log(java.util.logging.Level.WARNING,"WIGO recovered from an internal error",failure);}
    private void checkConfig(){
        try{
            long modified=Files.getLastModifiedTime(configPath()).toMillis(),size=Files.size(configPath());if(modified==fileStamp&&size==fileSize)return;
            // Remember a broken file too, so it is reported once instead of every five seconds.
            fileStamp=modified;fileSize=size;apply(MenuConfig.read(configPath()));
        }catch(Exception invalid){
            // A locked or missing file may come back unchanged, so read it again next time.
            if(invalid instanceof java.io.IOException){fileStamp=-1;fileSize=-1;}
            String error=String.valueOf(invalid.getMessage());if(!error.equals(configError)){configError=error;getLogger().warning("Invalid WIGO config; keeping last valid rules: "+error);}}
    }
    private void apply(MenuConfig next){policy=next;relay.policy(next);configError="";}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        String action=args.length==1?args[0].toLowerCase(Locale.ROOT):"";
        if(action.equals("reload")){
            try{MenuConfig next=MenuConfig.read(configPath());enqueue(()->apply(next));sender.sendMessage("WIGO: configuration reloaded.");}
            catch(Exception invalid){sender.sendMessage("WIGO: the configuration was not changed. "+invalid.getMessage());}
            return true;
        }
        if(!action.equals("status"))return false;
        RelayEngine.Status now=relay.status();int online=mailboxes.size();
        sender.sendMessage("WIGO "+getDescription().getVersion()+" on "+getServer().getName());
        sender.sendMessage("Players with WIGO: "+now.connected()+" of "+online+". Menus being shown: "+now.shared()+".");
        if(!now.incompatible().isEmpty())sender.sendMessage("Incompatible WIGO version: "+String.join(", ",now.incompatible().subList(0,Math.min(10,now.incompatible().size())))+(now.incompatible().size()>10?" and "+(now.incompatible().size()-10)+" more":""));
        sender.sendMessage("Players without WIGO: "+(policy.allowClientsWithoutMod()?"allowed":"not allowed")+". Maximum distance: "+policy.maxMenuDistance()+" blocks.");
        sender.sendMessage(configError.isEmpty()?"Configuration: OK.":"Configuration has an error, the last valid rules are active: "+configError);
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){
        List<String> found=new ArrayList<>();if(args.length==1)for(String option:dev.wigo.compat.Java8.list("status","reload"))if(option.startsWith(args[0].toLowerCase(Locale.ROOT)))found.add(option);return found;
    }
    private void enqueue(Runnable work){inbox.add(work);}
    @EventHandler public void join(PlayerJoinEvent event){start(event.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent event){UUID id=event.getPlayer().getUniqueId();Mailbox old=mailboxes.remove(id);if(old!=null)old.retired=true;enqueue(()->relay.disconnect(id));}
    private void start(Player player){
        UUID id=player.getUniqueId();Mailbox box=mailboxes.computeIfAbsent(id,ignored->new Mailbox());if(!box.started.compareAndSet(false,true))return;
        Runnable pulse=()->{
            if(box.retired||!isEnabled()||!player.isOnline())return;
            if(box.failure!=null){player.kickPlayer(box.failure);return;}
            // Checked four times a second. Until then a new player stays hidden, never the opposite.
            if(!box.confirmed)box.visible=dev.wigo.compat.Java8.set();
            else if(box.visibilityChecks++%5==0){Set<UUID> seen=new HashSet<>();for(Player other:getServer().getOnlinePlayers())if(player.canSee(other))seen.add(other.getUniqueId());box.visible=Collections.unmodifiableSet(seen);}
            Location pos=player.getLocation();PlayerSnapshot snap=new PlayerSnapshot(id,player.getName(),player.getWorld().getUID(),pos.getX(),pos.getY(),pos.getZ(),pos.getYaw(),player.getGameMode()==GameMode.SPECTATOR,player.hasPotionEffect(PotionEffectType.INVISIBILITY),player.isSleeping(),System.currentTimeMillis(),box.visible);
            // Only the newest position matters, so a slow relay never collects a backlog of them.
            if(box.position.getAndSet(snap)==null)enqueue(()->relay.snapshot(box.position.getAndSet(null)));
            // Bukkit silently drops messages for a channel the client has not registered yet. Some clients ask for the plugin first.
            if(!box.registered)box.registered=player.getListeningPluginChannels().contains("wigo:menu_v4");
            if(box.registered)for(int i=0;i<64;i++){byte[] data=box.outgoing.poll();if(data==null)break;box.bytes.addAndGet(-data.length);player.sendPluginMessage(this,"wigo:menu_v4",data);}
            if(!policy.allowClientsWithoutMod()&&!box.confirmed&&System.nanoTime()-box.joinedAt>10_000_000_000L)player.kickPlayer(box.incompatible?"Your WIGO version does not work with this server. Install WIGO "+getDescription().getVersion()+" and reconnect.":"This server requires WIGO on your client. Install WIGO for your Minecraft version and reconnect.");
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
        byte[] owned=bytes.clone();
        // Counted per player: a busy server must not disconnect anybody after a pause.
        if(box.pending.incrementAndGet()>4096||box.pendingBytes.addAndGet(owned.length)>16<<20){box.failure="WIGO received too many pending menu updates. Please reconnect.";return;}
        enqueue(()->{box.pending.decrementAndGet();box.pendingBytes.addAndGet(-owned.length);relay.receive(id,channel,owned);});
    }
    @Override public void onDisable(){for(Mailbox box:mailboxes.values())box.retired=true;mailboxes.clear();if(worker!=null)worker.shutdownNow();inbox.clear();getServer().getMessenger().unregisterIncomingPluginChannel(this);getServer().getMessenger().unregisterOutgoingPluginChannel(this);}
    private static final class Mailbox {final AtomicBoolean started=new AtomicBoolean();final long joinedAt=System.nanoTime();final Queue<byte[]> outgoing=new ConcurrentLinkedQueue<>();final AtomicInteger bytes=new AtomicInteger(),pending=new AtomicInteger(),pendingBytes=new AtomicInteger();final java.util.concurrent.atomic.AtomicReference<PlayerSnapshot> position=new java.util.concurrent.atomic.AtomicReference<>();volatile boolean confirmed,retired,incompatible;boolean registered;int visibilityChecks;Set<UUID> visible=dev.wigo.compat.Java8.set();volatile String failure;}
}
