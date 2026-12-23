package dev.wigo.bukkit;
import com.google.gson.*;
import dev.wigo.config.*;
import dev.wigo.protocol.*;
import java.util.*;
import java.util.function.Consumer;

/** Single-threaded relay over immutable player snapshots; no Bukkit/world access here. */
public final class RelayEngine {
    @com.github.bsideup.jabel.Desugar
    public record Output(UUID player,byte[] bytes) {}
    private final Consumer<Output> output;
    private final Map<UUID,Peer> peers=new HashMap<>();
    @com.github.bsideup.jabel.Desugar
    private record PendingText(UUID source,UUID viewer,JsonElement reference,long expires){}
    private final Map<Long,PendingText> pendingTexts=new HashMap<>();private long nextText;
    private MenuConfig policy=MenuConfig.defaults();private long policyRevision;
    public RelayEngine(Consumer<Output> output){this.output=output;}
    public void policy(MenuConfig next){policy=Objects.requireNonNull(next);policyRevision++;}
    public boolean connected(UUID id){Peer p=peers.get(id);return p!=null&&p.wire.negotiated;}
    public void snapshot(PlayerSnapshot snapshot){
        Peer p=peers.computeIfAbsent(snapshot.id(),Peer::new);
        if(p.position==null)p.yaw=snapshot.yaw();
        p.position=snapshot;
    }
    public void disconnect(UUID id){pendingTexts.values().removeIf(p->p.source.equals(id)||p.viewer.equals(id));Peer removed=peers.remove(id);if(removed!=null)for(UUID viewer:removed.watchers)send(viewer,base(removed,"close"),false);for(Peer p:peers.values())p.watchers.remove(id);}
    public void receive(UUID id,String channel,byte[] data){
        Peer p=peers.computeIfAbsent(id,Peer::new);
        long bucket=System.nanoTime()/50_000_000L;if(p.inputBucket!=bucket){p.inputBucket=bucket;p.inputs=0;p.inputBytes=0;}
        if(++p.inputs>24||(p.inputBytes+=data.length)>512*1024)return;
        try{
            JsonObject j=WireFrames.decode(data,channel.equals("wigo:activity_v4")?1024:Wire.MAX_TEXT,p.wire);
            String op=j.has("op")?j.get("op").getAsString():"";
            if(op.equals("plugin_probe")){hello(p,j);return;}
            if(!p.wire.negotiated)return;
            if(op.equals("text_request")||op.equals("text_reply")){textFallback(p,j);return;}
            if(op.equals("network_hello"))return;
            if(op.equals("network_reset")){p.wire.resetEncoder();for(Peer owner:peers.values())owner.watchers.remove(id);return;}
            if(op.equals("decode_error")){p.scene=null;resync(p);return;}
            if(channel.equals("wigo:activity_v4")){activity(p,j);return;}
            if(op.equals("batch")){
                var activity=j.get("activity");if(activity!=null&&!activity.isJsonNull())activity(p,activity.getAsJsonObject());
                var parts=j.getAsJsonArray("gui");if(parts.size()>4)return;for(var part:parts)gui(p,part.getAsJsonObject());return;
            }
            if(op.equals("experimental_caps")){p.experimentalMods=ExperimentalAccess.read(j);return;}
            if(op.equals("share_rules")){
                long revision=j.get("revision").getAsLong();if(revision<1||revision<p.rulesRevision)return;
                SharingRules rules=SharingRules.parse(j.getAsJsonObject("rules"));p.rules=rules;p.rulesRevision=revision;return;
            }
            gui(p,j);
        }catch(RuntimeException malformed){
            p.scene=null;p.wire.resetEncoder();send(p.id,message("network_reset"),true);resync(p);
        }
    }
    private void hello(Peer p,JsonObject j){
        if(p.wire.negotiated)return;
        if(!j.has("dictionary")||!WireDictionary.HASH.equals(j.get("dictionary").getAsString())||!j.has("format")||j.get("format").getAsInt()!=5)return;
        p.wire.compact=true;p.wire.shortText=ShortTextDictionary.supports(j);p.wire.negotiated=true;
        var ready=message("network_ready");ready.addProperty("plugin",true);ready.addProperty("format",5);ready.addProperty("dictionary",WireDictionary.HASH);ready.addProperty("translations",true);ready.addProperty("smooth",true);ready.addProperty("observers",true);ready.addProperty("sceneFormat",2);ready.addProperty("packetFormat",1);ready.addProperty("textFormat",p.wire.shortText?1:0);ready.addProperty("textDictionary",ShortTextDictionary.HASH);ready.addProperty("serverTime",System.currentTimeMillis());send(p.id,ready,true);
    }
    private void activity(Peer p,JsonObject j){
        if(j.get("version").getAsInt()!=Wire.VERSION)return;
        String kind=j.get("kind").getAsString(),menu=j.has("menu")?j.get("menu").getAsString():"";
        if(!dev.wigo.compat.Java8.set("none","gui","unsupported").contains(kind)||!menu.isEmpty()&&!MenuCatalog.known(menu))return;
        long session=j.get("session").getAsLong(),rules=j.has("rules")?j.get("rules").getAsLong():0;float x=j.get("x").getAsFloat(),y=j.get("y").getAsFloat();
        if(session<0||rules<0||!Float.isFinite(x)||!Float.isFinite(y))return;
        int distance=j.has("distance")?SharingDistance.validate(j.get("distance").getAsInt()):SharingDistance.DEFAULT;
        String panel=j.has("panel")?j.get("panel").getAsString():"";if(panel.length()>256)return;
        boolean share=j.get("share").getAsBoolean(),receive=j.get("receive").getAsBoolean(),smooth=j.has("smooth")&&j.get("smooth").getAsBoolean(),observers=j.has("observers")&&j.get("observers").getAsBoolean();
        CursorStyle cursor=j.has("cursorStyle")?CursorStyle.fromId(j.get("cursorStyle").getAsInt()):p.cursor;
        String module=menu.equals(MenuCatalog.EXPERIMENTAL)&&j.has("module")?j.get("module").getAsString():"";
        if(menu.equals(MenuCatalog.EXPERIMENTAL)&&!ExperimentalAccess.validId(module))return;
        if(p.session!=session||!p.kind.equals(kind)||!p.menu.equals(menu)||!p.module.equals(module)){
            for(UUID viewer:p.watchers)send(viewer,base(p,"close"),false);
            p.watchers.clear();
            p.scene=null;
            p.previous=new JsonArray[0];
            p.revision=0;
            p.inputRevision=0;
            p.demand=false;
            p.session=session;
            // Clients reset their displayed count on each new menu.
            p.count=-1;
            if(p.position!=null)p.yaw=p.position.yaw();
        }
        p.module=module;p.kind=kind;p.menu=menu;p.share=share;p.receive=receive;p.smooth=smooth;p.observers=observers;p.distance=distance;p.expectedRules=rules;p.x=Math.max(-16,Math.min(x,528));p.y=Math.max(-16,Math.min(y,400));p.panel=panel;p.cursor=cursor;
    }
    private void gui(Peer p,JsonObject j){
        if(!eligible(p)||!p.demand||!p.kind.equals("gui"))return;
        String op=j.get("op").getAsString();if(!dev.wigo.compat.Java8.set("ui_begin","ui_patch","ui_commit","ui_update").contains(op))return;
        if(j.get("session").getAsLong()!=p.session)return;
        if(p.scene==null)p.scene=new GuiScene(p.session,0,!p.module.isEmpty());
        try{p.scene.accept(j);}catch(RuntimeException invalid){p.scene=null;resync(p);}
    }
    private boolean currentViewer(Peer owner,Peer viewer){
        return owner!=null&&viewer!=null&&owner!=viewer&&owner.watchers.contains(viewer.id)&&eligible(owner)&&viewer.receive&&viewer.wire.negotiated
                &&owner.position!=null&&viewer.position!=null&&System.currentTimeMillis()-owner.position.capturedAt()<2000&&System.currentTimeMillis()-viewer.position.capturedAt()<2000
                &&owner.position.world().equals(viewer.position.world())&&owner.position.distanceSquared(viewer.position)<=Math.pow(distance(owner),2)
                &&ExperimentalAccess.allows(owner.module,viewer.experimentalMods)&&owner.rules.allowsPlayer(viewer.id,viewer.position.name())
                &&(policy.allowSmoothMode()&&viewer.smooth||owner.rules.allowsPosition(viewer.position.x()-owner.position.x(),viewer.position.z()-owner.position.z(),owner.yaw,owner.position.sleeping()&&owner.menu.equals("minecraft:chat")?0:SharingRules.PANEL_FORWARD_OFFSET));
    }
    private static boolean contains(JsonElement value,JsonElement reference){
        if(value.equals(reference))return true;
        if(value.isJsonArray()){for(JsonElement part:value.getAsJsonArray())if(contains(part,reference))return true;}
        else if(value.isJsonObject()){for(var entry:value.getAsJsonObject().entrySet())if(contains(entry.getValue(),reference))return true;}
        return false;
    }
    private static boolean caption(Peer owner,JsonElement reference){
        if(owner.scene==null||!owner.scene.ready)return false;if(contains(owner.scene.titleValue(),reference))return true;
        for(JsonArray command:owner.scene.commands())if(contains(command,reference))return true;return false;
    }
    private void textFallback(Peer sender,JsonObject packet){
        long now=System.currentTimeMillis();pendingTexts.values().removeIf(p->p.expires<now);
        if(packet.get("op").getAsString().equals("text_request")){
            JsonElement reference=packet.get("reference");ProtocolText.validate(reference,2048);if(!ProtocolText.isReference(reference))return;
            Peer owner=peers.get(UUID.fromString(packet.get("actor").getAsString()));
            if(!currentViewer(owner,sender)||!caption(owner,reference)||pendingTexts.size()>=512||pendingTexts.values().stream().filter(p->p.viewer.equals(sender.id)).count()>=32)return;
            long id=++nextText;pendingTexts.put(id,new PendingText(owner.id,sender.id,reference.deepCopy(),now+10000));var request=message("text_request");request.addProperty("request",id);request.add("reference",reference);send(owner.id,request,true);
        }else{
            long id=packet.get("request").getAsLong();PendingText pending=pendingTexts.get(id);if(pending==null||!pending.source.equals(sender.id))return;
            JsonElement value=packet.get("value");if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString()||value.getAsString().length()>2048)return;
            Peer viewer=peers.get(pending.viewer);if(!currentViewer(sender,viewer)||!caption(sender,pending.reference)){pendingTexts.remove(id);return;}
            pendingTexts.remove(id);var reply=message("text_reply");reply.addProperty("actor",sender.id.toString());reply.add("reference",pending.reference);reply.add("value",value);send(viewer.id,reply,true);
        }
    }
    private void resync(Peer p){var j=message("ui_resync");j.addProperty("session",p.session);send(p.id,j,false);}
    private boolean eligible(Peer p){return p.wire.negotiated&&p.position!=null&&!p.position.spectator()&&p.share&&p.expectedRules==p.rulesRevision&&dev.wigo.compat.Java8.set("gui","unsupported").contains(p.kind)&&!p.menu.isEmpty()&&policy.allows(p.menu)&&p.rules.allowsMenu(p.menu);}
    private int distance(Peer p){return SharingDistance.effective(p.distance,policy.maxMenuDistance(),policy.allowPlayerDistance());}
    public void tick(long now){
        pendingTexts.values().removeIf(p->p.expires<now);
        List<Peer> live=peers.values().stream().filter(p->p.position!=null&&now-p.position.capturedAt()<2000).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(),java.util.Collections::unmodifiableList));
        Map<UUID,List<Peer>> audiences=new HashMap<>();
        for(Peer viewer:live){
            if(!viewer.wire.negotiated)continue;
            if(viewer.policyRevision!=policyRevision){var j=message("server_rules");var blocked=new JsonArray();policy.blocked().stream().sorted().forEach(blocked::add);j.add("blocked",blocked);j.addProperty("maxDistance",policy.maxMenuDistance());j.addProperty("personalDistance",policy.allowPlayerDistance());j.addProperty("observerCounter",policy.allowObserverCounter());j.addProperty("smoothMode",policy.allowSmoothMode());send(viewer.id,j,false);viewer.policyRevision=policyRevision;}
            if(!viewer.receive)continue;
            live.stream().filter(owner->owner!=viewer&&eligible(owner)&&owner.position.world().equals(viewer.position.world())&&owner.position.distanceSquared(viewer.position)<=Math.pow(distance(owner),2)
                &&ExperimentalAccess.allows(owner.module,viewer.experimentalMods)&&owner.rules.allowsPlayer(viewer.id,viewer.position.name())&&(policy.allowSmoothMode()&&viewer.smooth||owner.rules.allowsPosition(viewer.position.x()-owner.position.x(),viewer.position.z()-owner.position.z(),owner.yaw,owner.position.sleeping()&&owner.menu.equals("minecraft:chat")?0:SharingRules.PANEL_FORWARD_OFFSET)))
                .sorted(Comparator.comparingDouble(p->p.position.distanceSquared(viewer.position))).limit(8).forEach(owner->audiences.computeIfAbsent(owner.id,k->new ArrayList<>()).add(viewer));
        }
        for(Peer owner:peers.values()){
            List<Peer> audience=audiences.getOrDefault(owner.id,dev.wigo.compat.Java8.list());boolean needed=eligible(owner)&&!audience.isEmpty();
            if(owner.demand!=needed){owner.demand=needed;var j=message("ui_demand");j.addProperty("session",owner.session);j.addProperty("needed",needed);j.addProperty("richText",true);send(owner.id,j,false);}
            if(owner.observers&&policy.allowObserverCounter()){
                int count=(int)audience.stream().filter(p->(policy.countInvisibleObservers()||!p.position.invisible())&&(policy.countSpectatorObservers()||!p.position.spectator())).count();
                if(count!=owner.count){var j=message("observers");j.addProperty("session",owner.session);j.addProperty("count",count);send(owner.id,j,false);owner.count=count;}
            }else owner.count=-1;
            Set<UUID> next=new HashSet<>();if(needed)for(Peer p:audience)next.add(p.id);
            for(UUID removed:owner.watchers)if(!next.contains(removed))send(removed,base(owner,"close"),false);
            if(!needed){owner.watchers.clear();owner.scene=null;owner.inputRevision=0;owner.revision=0;owner.previous=new JsonArray[0];continue;}
            if(owner.kind.equals("gui")&&(owner.scene==null||!owner.scene.ready)){for(UUID viewer:owner.watchers)send(viewer,base(owner,"close"),false);owner.watchers.clear();continue;}
            boolean changed=owner.scene!=null&&owner.scene.revision!=owner.inputRevision;if(changed)owner.revision++;
            for(Peer viewer:audience){
                boolean added=!owner.watchers.contains(viewer.id);
                if(added){var open=base(owner,"open");open.addProperty("kind",owner.kind);if(!owner.module.isEmpty())open.addProperty("module",owner.module);open.addProperty("size",0);open.addProperty("rows",0);open.addProperty("name",owner.position.name());open.addProperty("yaw",owner.yaw);open.addProperty("side",owner.rules.side().name());open.addProperty("distance",distance(owner));open.addProperty("panel",owner.panel);open.addProperty("width",owner.scene==null?176:owner.scene.width());open.addProperty("height",owner.scene==null?64:owner.scene.height());open.addProperty("uiRevision",Math.max(0,owner.revision-1));send(viewer.id,open,false);}
                if(owner.scene!=null&&(added||changed))for(var j:GuiScene.messages(owner.session,owner.revision,owner.scene.titleValue(),owner.scene.rect(),owner.scene.commands(),added?new JsonArray[0]:owner.previous,owner.scene.carried(),added,true,true)){j.addProperty("actor",owner.id.toString());send(viewer.id,j,false);}
                if(owner.scene==null&&added){var commit=base(owner,"commit");commit.addProperty("revision",1);send(viewer.id,commit,false);}
                String cursorKey=owner.x+":"+owner.y+":"+owner.cursor.id+":"+owner.rules.side()+":"+distance(owner);
                if(added||changed||!cursorKey.equals(owner.cursorKey)){
                    var cursor=base(owner,"cursor");cursor.addProperty("x",owner.x);cursor.addProperty("y",owner.y);cursor.addProperty("hover",-1);cursor.addProperty("cursorStyle",owner.cursor.id);send(viewer.id,cursor,false);
                    var side=base(owner,"side");side.addProperty("side",owner.rules.side().name());send(viewer.id,side,false);
                    var distance=base(owner,"distance");distance.addProperty("distance",distance(owner));send(viewer.id,distance,false);
                }
            }
            owner.cursorKey=owner.x+":"+owner.y+":"+owner.cursor.id+":"+owner.rules.side()+":"+distance(owner);owner.watchers=next;
            if(changed){owner.previous=owner.scene.commands();owner.inputRevision=owner.scene.revision;}
        }
    }
    private void send(UUID id,JsonObject j,boolean legacy){Peer peer=peers.get(id);if(peer!=null&&peer.wire.negotiated)output.accept(new Output(id,WireFrames.encode(j,peer.wire,legacy)));}
    private static JsonObject message(String op){var j=new JsonObject();j.addProperty("op",op);return j;}
    private static JsonObject base(Peer p,String op){var j=message(op);j.addProperty("actor",p.id.toString());j.addProperty("session",p.session);return j;}
    private static final class Peer {
        String module="";Set<String> experimentalMods=dev.wigo.compat.Java8.set();
        final UUID id;final WireFrames.Session wire=new WireFrames.Session();PlayerSnapshot position;String kind="none",menu="",panel="",cursorKey="";long session,rulesRevision,expectedRules,policyRevision=-1,inputRevision,revision,inputBucket;
        SharingRules rules=SharingRules.defaults();boolean share,receive,smooth,observers,demand;float yaw,x=-16,y=-16;int distance=SharingDistance.DEFAULT,count=-1,inputs,inputBytes;CursorStyle cursor=CursorStyle.ARROW;GuiScene scene;Set<UUID> watchers=new HashSet<>();JsonArray[] previous=new JsonArray[0];Peer(UUID id){this.id=id;}
    }
}
