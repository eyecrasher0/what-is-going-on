package dev.wigo.bukkit;
import com.google.gson.*;
import dev.wigo.config.*;
import dev.wigo.protocol.*;
import java.util.*;

/** Executable compatibility and privacy checks, independent of a running Bukkit server. */
public final class BridgeTest {
    private static int checks;
    private static void require(boolean pass,String name){checks++;if(!pass)throw new AssertionError(name);}
    public static void main(String[] args){frames();earlyHello();menuTransition();relay();experimental();isolation();vanished();handshake();traffic();burst();policy();MenuConfigTest.run();System.out.println("WIGO BUKKIT BRIDGE PASSED: "+checks+" checks");}
    private static void frames(){
        for(boolean compact:new boolean[]{false,true}){
            var a=new WireFrames.Session();a.compact=compact;a.shortText=true;var b=new WireFrames.Session();b.compact=compact;
            for(int i=0;i<100;i++){
                var j=new JsonObject();j.addProperty("op","cursor");j.addProperty("actor","12345678-1234-5678-1234-567812345678");j.addProperty("session",7);j.addProperty("x",i/4f);j.addProperty("y",3);j.addProperty("hover",-1);j.addProperty("label","Инвентарь 🌎 "+i);
                byte[] frame=WireFrames.encode(j,a,!compact);require(WireFrames.decode(frame,16384,b).equals(j),"v4/v5 round trip");
            }
            var j=new JsonObject();j.addProperty("op","stress");j.addProperty("text","備えあれば憂いなし🌎".repeat(800));byte[] packed=WireFrames.encode(j,a,!compact);require(packed.length<j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length,"Unicode compression");require(WireFrames.decode(packed,16384,b).equals(j),"Unicode snapshot lossless");
            try{WireFrames.decode(Arrays.copyOf(packed,packed.length-1),16384,b);throw new AssertionError("Truncated frame accepted");}catch(RuntimeException expected){checks++;}
            byte[] trailing=Arrays.copyOf(packed,packed.length+1);try{WireFrames.decode(trailing,16384,b);throw new AssertionError("Trailing frame accepted");}catch(RuntimeException expected){checks++;}
        }
    }
    private static void earlyHello(){
        UUID id=UUID.randomUUID();var client=new WireFrames.Session();List<JsonObject> replies=new ArrayList<>();RelayEngine engine=new RelayEngine(out->replies.add(WireFrames.decode(out.bytes(),16384,client)));
        var hello=new JsonObject();hello.addProperty("op","plugin_probe");hello.addProperty("format",5);hello.addProperty("dictionary",WireDictionary.HASH);engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,client,true));
        require(engine.connected(id)&&replies.size()==1&&replies.get(0).get("plugin").getAsBoolean(),"One-shot discovery survives arrival before the first player snapshot");
        engine.snapshot(position(id,"Early",UUID.randomUUID(),0,System.currentTimeMillis()));require(engine.connected(id),"First entity tick preserves the early handshake");
    }
    private static void menuTransition(){
        UUID owner=UUID.randomUUID(), viewer=UUID.randomUUID(), world=UUID.randomUUID();
        long now=System.currentTimeMillis();
        Map<UUID,List<JsonObject>> log=new HashMap<>();
        Map<UUID,WireFrames.Session> wire=new HashMap<>();
        RelayEngine engine=new RelayEngine(out->log.computeIfAbsent(out.player(),id->new ArrayList<>())
                .add(WireFrames.decode(out.bytes(),16384,wire.get(out.player()))));
        for(UUID id:List.of(owner,viewer)){
            var peer=new WireFrames.Session();
            wire.put(id,peer);
            var hello=new JsonObject();
            hello.addProperty("op","plugin_probe");
            hello.addProperty("format",5);
            hello.addProperty("dictionary",WireDictionary.HASH);
            engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,peer,true));
            peer.compact=true;
        }
        var activity=new JsonObject();
        activity.addProperty("version",Wire.VERSION);
        activity.addProperty("kind","gui");
        activity.addProperty("menu","minecraft:inventory");
        activity.addProperty("session",1);
        activity.addProperty("x",0);
        activity.addProperty("y",0);
        activity.addProperty("share",true);
        activity.addProperty("receive",true);
        activity.addProperty("observers",true);
        // The plugin can receive a client's first activity before the first entity tick.
        engine.receive(owner,"wigo:activity_v4",WireFrames.encode(activity,wire.get(owner),false));
        engine.snapshot(position(owner,"Owner",world,0,now));
        engine.snapshot(position(viewer,"Viewer",world,2,now));
        inputActivity(engine,viewer,false,true,wire.get(viewer),0);
        engine.tick(now);
        require(ops(log,owner,"network_reset").isEmpty(),"A menu opened during login needs no decoder reset");
        require(ops(log,owner,"ui_demand").size()==1,"The initial menu is captured on the first entity tick");
        require(ops(log,owner,"observers").get(0).get("count").getAsInt()==1,"One visible observer");
        activity.addProperty("menu","minecraft:pause");
        activity.addProperty("session",2);
        engine.receive(owner,"wigo:activity_v4",WireFrames.encode(activity,wire.get(owner),false));
        engine.tick(now+50);
        engine.tick(now+100);
        var counts=ops(log,owner,"observers");
        require(counts.size()==2&&counts.get(1).get("session").getAsInt()==2
                &&counts.get(1).get("count").getAsInt()==1,"Send the same observer count once for a new menu");
        engine.snapshot(new PlayerSnapshot(viewer,"Viewer",world,2,64,0,0,false,true,false,now+150));
        engine.tick(now+150);
        require(ops(log,owner,"observers").get(2).get("count").getAsInt()==0,"Invisible viewer omitted from the counter");
        require(ops(log,owner,"ui_demand").size()==2,"Hidden viewer still receives menus");
    }
    private static void relay(){
        Map<UUID,List<JsonObject>> received=new HashMap<>();Map<UUID,WireFrames.Session> clients=new HashMap<>();UUID owner=UUID.randomUUID(),viewer=UUID.randomUUID(),vanilla=UUID.randomUUID(),world=UUID.randomUUID();long now=System.currentTimeMillis();
        var engine=new RelayEngine(out->{var peer=clients.get(out.player());if(peer==null)throw new AssertionError("Vanilla client received a WIGO packet");received.computeIfAbsent(out.player(),k->new ArrayList<>()).add(WireFrames.decode(out.bytes(),16384,peer));});
        engine.snapshot(position(owner,"Owner",world,0,now));engine.snapshot(position(viewer,"Viewer",world,2,now));engine.snapshot(position(vanilla,"Vanilla",world,1,now));
        for(UUID id:List.of(owner,viewer)){
            var wire=new WireFrames.Session();clients.put(id,wire);var hello=new JsonObject();hello.addProperty("op","plugin_probe");hello.addProperty("format",5);hello.addProperty("dictionary",WireDictionary.HASH);hello.addProperty("textFormat",1);hello.addProperty("textDictionary",ShortTextDictionary.HASH);
            engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,wire,true));wire.compact=true;wire.shortText=true;wire.negotiated=true;
            require(received.get(id).get(0).get("plugin").getAsBoolean(),"Plugin discovery reply");
            var rules=new JsonObject();rules.addProperty("op","share_rules");rules.addProperty("revision",1);rules.add("rules",SharingRules.defaults().json());input(engine,id,rules,wire);
        }
        inputActivity(engine,owner,true,false,clients.get(owner),1);inputActivity(engine,viewer,false,true,clients.get(viewer),1);engine.tick(now);
        require(ops(received,owner,"ui_demand").stream().anyMatch(j->j.get("needed").getAsBoolean()),"Nearby observer requests capture");
        JsonArray rect=new JsonArray();for(int v:new int[]{0,0,176,166})rect.add(v);
        JsonArray fill=new JsonArray();fill.add("r");fill.add(JsonNull.INSTANCE);fill.add(JsonNull.INSTANCE);for(int v:new int[]{0,0,176,166,0xFFCCCCCC,0xFFCCCCCC})fill.add(v);
        JsonObject reference=JsonParser.parseString("{\"$text\":["+WireDictionary.key("container.inventory")+",0,[],false]}").getAsJsonObject();
        for(var packet:GuiScene.messages(1,1,reference,rect,new JsonArray[]{fill},new JsonArray[0],JsonNull.INSTANCE,true,true,true))input(engine,owner,packet,clients.get(owner));
        engine.tick(now+50);require(ops(received,viewer,"open").size()==1,"Observer opens menu");require(!ops(received,viewer,"ui_update").isEmpty(),"Observer receives complete native description");require(!received.containsKey(vanilla),"Non-mod client gets no payloads");
        var request=new JsonObject();request.addProperty("op","text_request");request.addProperty("actor",owner.toString());request.add("reference",reference);input(engine,viewer,request,clients.get(viewer));require(ops(received,owner,"text_request").size()==1,"Translation fallback only asks the current menu owner");
        var asked=ops(received,owner,"text_request").get(0);var reply=new JsonObject();reply.addProperty("op","text_reply");reply.add("request",asked.get("request"));reply.addProperty("value","Inventory fallback");input(engine,viewer,reply,clients.get(viewer));require(ops(received,viewer,"text_reply").isEmpty(),"Observer cannot forge owner's caption reply");
        input(engine,owner,reply,clients.get(owner));require(ops(received,viewer,"text_reply").size()==1&&ops(received,viewer,"text_reply").get(0).get("value").getAsString().equals("Inventory fallback"),"Missing local translation gets owner's literal fallback");
        int initial=received.get(viewer).size();engine.tick(now+100);require(received.get(viewer).size()==initial,"Unchanged scene/cursor sends no data");
        engine.snapshot(position(viewer,"Viewer",world,20,now+150));engine.tick(now+150);require(ops(received,viewer,"close").size()==1,"Leaving radius closes menu");require(ops(received,owner,"ui_demand").get(1).get("needed").getAsBoolean()==false,"No observers stops source capture");
        engine.snapshot(position(viewer,"Viewer",UUID.randomUUID(),1,now+200));engine.tick(now+200);require(ops(received,viewer,"open").size()==1,"Different worlds excluded");
        engine.snapshot(position(viewer,"Viewer",world,1,now+250));
        SharingRules hidden=new SharingRules(SharingRules.Mode.WHITELIST,SharingRules.Side.BOTH,Set.of(),List.of());var rules=new JsonObject();rules.addProperty("op","share_rules");rules.addProperty("revision",2);rules.add("rules",hidden.json());input(engine,owner,rules,clients.get(owner));inputActivity(engine,owner,true,false,clients.get(owner),2);engine.tick(now+250);require(ops(received,viewer,"open").size()==1,"Server enforces owner whitelist");
        engine.disconnect(owner);require(!engine.connected(owner),"Disconnect removes session");
    }
    private static void experimental(){
        UUID owner=UUID.randomUUID(),viewer=UUID.randomUUID(),world=UUID.randomUUID();long now=System.currentTimeMillis();Map<UUID,List<JsonObject>> log=new HashMap<>();Map<UUID,WireFrames.Session> wire=new HashMap<>();
        RelayEngine engine=new RelayEngine(out->log.computeIfAbsent(out.player(),id->new ArrayList<>()).add(WireFrames.decode(out.bytes(),16384,wire.get(out.player()))));
        for(UUID id:List.of(owner,viewer)){
            engine.snapshot(position(id,id==owner?"Owner":"Viewer",world,id==owner?0:2,now));var peer=new WireFrames.Session();wire.put(id,peer);var hello=new JsonObject();hello.addProperty("op","plugin_probe");hello.addProperty("format",5);hello.addProperty("dictionary",WireDictionary.HASH);engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,peer,true));peer.compact=true;
        }
        inputActivity(engine,viewer,false,true,wire.get(viewer),0);
        var activity=new JsonObject();activity.addProperty("version",4);activity.addProperty("kind","gui");activity.addProperty("menu",MenuCatalog.EXPERIMENTAL);activity.addProperty("module","example_menu");activity.addProperty("session",1);activity.addProperty("window",0);activity.addProperty("x",0);activity.addProperty("y",0);activity.addProperty("hover",-1);activity.addProperty("share",true);activity.addProperty("receive",true);
        engine.receive(owner,"wigo:activity_v4",WireFrames.encode(activity,wire.get(owner),false));engine.tick(now);require(ops(log,owner,"ui_demand").isEmpty(),"Experimental menu contents not requested without observer opt-in");
        var caps=new JsonObject();caps.addProperty("op","experimental_caps");caps.addProperty("enabled",true);JsonArray mods=new JsonArray();mods.add("unrelated_mod");caps.add("mods",mods);input(engine,viewer,caps,wire.get(viewer));engine.tick(now+50);require(ops(log,owner,"ui_demand").isEmpty(),"Observer missing required menu mod excluded");
        mods.add("example_menu");input(engine,viewer,caps,wire.get(viewer));engine.tick(now+100);require(ops(log,owner,"ui_demand").size()==1&&ops(log,owner,"ui_demand").get(0).get("needed").getAsBoolean(),"Matching installed mod enables experimental capture");
        JsonArray rect=new JsonArray();for(int v:new int[]{0,0,100,80})rect.add(v);JsonArray fill=new JsonArray();fill.add("r");fill.add(JsonNull.INSTANCE);fill.add(JsonNull.INSTANCE);for(int v:new int[]{0,0,100,80,0xFFCCCCCC,0xFFCCCCCC})fill.add(v);
        JsonArray texture=new JsonArray();texture.add("b");texture.add(JsonNull.INSTANCE);texture.add(JsonNull.INSTANCE);texture.add("example_menu:textures/ui.png");for(int n:new int[]{0,0,100,80,0,1,0,1,-1})texture.add(n);
        try{GuiScene.validateCommand(texture);throw new AssertionError("Vanilla scene accepted mod texture");}catch(IllegalArgumentException expected){checks++;}
        GuiScene.validateCommand(texture,true);checks++;
        for(var packet:GuiScene.messages(1,1,new JsonPrimitive("Experimental"),rect,new JsonArray[]{texture},new JsonArray[0],JsonNull.INSTANCE,true,true,true))input(engine,owner,packet,wire.get(owner));engine.tick(now+150);require(ops(log,viewer,"open").size()==1,"Experimental semantic scene relayed to matching opted-in viewer");
        caps.addProperty("enabled",false);input(engine,viewer,caps,wire.get(viewer));engine.tick(now+200);require(ops(log,viewer,"close").size()==1,"Opting out closes experimental menu immediately");
        require(!ExperimentalAccess.allows("example_menu",Set.of("unrelated_mod")),"Different menu mod does not qualify");
        for(String invalid:List.of("minecraft","wigo","../example","","bad id","UpperCase"))require(!ExperimentalAccess.validId(invalid),"Invalid/reserved mod identifier rejected");
    }
    private static final class Room {
        final Map<UUID,List<JsonObject>> log=new HashMap<>();final Map<UUID,WireFrames.Session> wire=new HashMap<>();final List<String> warnings=new ArrayList<>();
        java.util.function.BiPredicate<UUID,JsonObject> broken=(id,j)->false;final UUID world=UUID.randomUUID();
        final RelayEngine engine=new RelayEngine(out->{JsonObject j=WireFrames.decode(out.bytes(),16384,wire.get(out.player()));if(broken.test(out.player(),j))throw new IllegalStateException("private text");log.computeIfAbsent(out.player(),id->new ArrayList<>()).add(j);},warnings::add);
        UUID join(String name,double x,long now){
            UUID id=UUID.randomUUID();var peer=new WireFrames.Session();wire.put(id,peer);engine.snapshot(position(id,name,world,x,now));
            var hello=new JsonObject();hello.addProperty("op","plugin_probe");hello.addProperty("format",5);hello.addProperty("dictionary",WireDictionary.HASH);engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,peer,true));peer.compact=true;return id;
        }
        void open(UUID id,float x,int distance){
            var j=new JsonObject();j.addProperty("version",4);j.addProperty("kind","unsupported");j.addProperty("menu","minecraft:inventory");j.addProperty("session",1);j.addProperty("x",x);j.addProperty("y",0);j.addProperty("share",true);j.addProperty("receive",false);j.addProperty("observers",true);j.addProperty("distance",distance);
            engine.receive(id,"wigo:activity_v4",WireFrames.encode(j,wire.get(id),false));
        }
        void watch(UUID id){inputActivity(engine,id,false,true,wire.get(id),0);}
        PlayerSnapshot seeing(UUID id,String name,double x,long now,Set<UUID> visible){return new PlayerSnapshot(id,name,world,x,64,0,0,false,false,false,now,visible);}
    }
    private static void isolation(){
        long now=System.currentTimeMillis();
        for(int order=0;order<8;order++){ // Map order is random, so the broken player comes both first and last.
            var room=new Room();UUID bad=room.join("Bad",0,now),good=room.join("Good",1,now),viewer=room.join("Viewer",2,now);
            room.open(bad,0,8);room.open(good,0,8);room.watch(viewer);
            room.broken=(id,j)->id.equals(viewer)&&j.get("op").getAsString().equals("commit")&&j.get("actor").getAsString().equals(bad.toString());
            for(int i=0;i<6;i++)room.engine.tick(now+i*50);
            require(ops(room.log,viewer,"open").stream().filter(j->j.get("actor").getAsString().equals(good.toString())).count()==1,"A broken menu does not affect other players");
            var badOpens=ops(room.log,viewer,"open").stream().filter(j->j.get("actor").getAsString().equals(bad.toString())).count();
            require(badOpens==3&&ops(room.log,viewer,"close").size()==3,"The broken menu is closed and paused after three failures: "+badOpens);
            require(room.warnings.size()==1&&room.warnings.get(0).contains("Bad")&&!room.warnings.get(0).contains("private"),"One warning without message contents");
            require(room.engine.status().connected()==3&&room.engine.status().shared()==1,"Status counts");
        }
        // The real client numbers its changes and starts again only after "needed": false.
        var scene=new Room();UUID owner=scene.join("Owner",0,now),watcher=scene.join("Watcher",1,now);
        var menu=new JsonObject();menu.addProperty("version",4);menu.addProperty("kind","gui");menu.addProperty("menu","minecraft:inventory");menu.addProperty("session",1);menu.addProperty("x",0);menu.addProperty("y",0);menu.addProperty("share",true);menu.addProperty("receive",false);
        scene.engine.receive(owner,"wigo:activity_v4",WireFrames.encode(menu,scene.wire.get(owner),false));scene.watch(watcher);
        int[] failures={1};scene.broken=(who,j)->who.equals(watcher)&&j.get("op").getAsString().equals("open")&&failures[0]-->0;
        JsonArray rect=new JsonArray(),fill=new JsonArray();for(int v:new int[]{0,0,176,166})rect.add(v);fill.add("r");fill.add(JsonNull.INSTANCE);fill.add(JsonNull.INSTANCE);for(int v:new int[]{0,0,176,166,-1,-1})fill.add(v);
        long revision=0;boolean capturing=false;int read=0;
        for(int i=0;i<8;i++){
            scene.engine.tick(now+i*50);var demands=ops(scene.log,owner,"ui_demand");
            for(;read<demands.size();read++){capturing=demands.get(read).get("needed").getAsBoolean();if(!capturing)revision=0;}
            if(capturing&&revision==0)for(var packet:GuiScene.messages(1,++revision,new JsonPrimitive("Menu"),rect,new JsonArray[]{fill},new JsonArray[0],JsonNull.INSTANCE,true,true,true))input(scene.engine,owner,packet,scene.wire.get(owner));
        }
        require(failures[0]<=0&&ops(scene.log,watcher,"open").size()==1&&!ops(scene.log,watcher,"ui_update").isEmpty(),"An unchanged menu comes back after one failure");
        var room=new Room();UUID id=room.join("Deep",0,now);String deep="1";for(int i=0;i<200;i++)deep="["+deep+"]";
        var j=new JsonObject();j.addProperty("op","ui_update");j.add("x",JsonParser.parseString(deep));
        room.engine.receive(id,"wigo:gui_v4",WireFrames.encode(j,room.wire.get(id),true));
        require(ops(room.log,id,"network_reset").size()==1,"Deeply nested message is rejected");
    }
    private static void vanished(){
        long now=System.currentTimeMillis();var room=new Room();UUID owner=room.join("Owner",0,now),staff=room.join("Staff",1,now);
        room.open(owner,0,8);room.watch(staff);
        room.engine.snapshot(room.seeing(owner,"Owner",0,now,Set.of(owner)));room.engine.snapshot(room.seeing(staff,"Staff",1,now,Set.of(owner,staff)));room.engine.tick(now);
        require(ops(room.log,staff,"open").size()==1,"Vanished staff can still watch");
        require(ops(room.log,owner,"observers").stream().allMatch(j->j.get("count").getAsInt()==0),"Vanished staff are not counted");
        room.engine.snapshot(room.seeing(owner,"Owner",0,now,Set.of(owner,staff)));room.engine.tick(now+50);
        require(ops(room.log,owner,"observers").stream().anyMatch(j->j.get("count").getAsInt()==1),"Visible staff are counted");
        room.engine.snapshot(room.seeing(staff,"Staff",1,now,Set.of(staff)));room.engine.tick(now+100);
        require(ops(room.log,staff,"close").size()==1,"A menu closes when its owner vanishes");
    }
    private static void handshake(){
        var room=new Room();UUID id=UUID.randomUUID();var peer=new WireFrames.Session();room.wire.put(id,peer);room.engine.snapshot(position(id,"Old",room.world,0,System.currentTimeMillis()));
        var hello=new JsonObject();hello.addProperty("op","plugin_probe");hello.addProperty("format",4);hello.addProperty("dictionary","other");
        for(int i=0;i<3;i++)room.engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,peer,true));room.engine.tick(System.currentTimeMillis());
        require(room.log.get(id).size()==1&&ops(room.log,id,"network_incompatible").size()==1,"An incompatible client is told once and gets nothing else");
        require(room.engine.incompatible(id)&&!room.engine.connected(id)&&room.engine.status().incompatible().equals(List.of("Old")),"Status names the incompatible client");
        hello.addProperty("format",5);hello.addProperty("dictionary",WireDictionary.HASH);room.engine.receive(id,"wigo:gui_v4",WireFrames.encode(hello,peer,true));
        require(room.engine.connected(id)&&!room.engine.incompatible(id),"A later compatible handshake works");
    }
    private static void traffic(){
        long now=System.currentTimeMillis();var room=new Room();UUID owner=room.join("Owner",0,now),viewer=room.join("Viewer",1,now);
        room.open(owner,0,8);room.watch(viewer);room.engine.tick(now);
        for(int i=1;i<=20;i++){int before=room.log.get(viewer).size();room.open(owner,i,8);room.engine.tick(now+i*50);var sent=room.log.get(viewer).subList(before,room.log.get(viewer).size());
            require(sent.size()==1&&sent.get(0).get("op").getAsString().equals("cursor")&&sent.get(0).get("x").getAsFloat()==i,"Every cursor step is sent, and nothing else");}
        int before=room.log.get(viewer).size();room.open(owner,20,5);room.engine.tick(now+1500);
        require(room.log.get(viewer).size()==before+2&&ops(room.log,viewer,"distance").get(0).get("distance").getAsInt()==5&&ops(room.log,viewer,"side").size()==1,"A changed distance is sent once");
    }
    /** After a server pause, everything the client sent meanwhile arrives at once. */
    private static void burst(){
        long now=System.currentTimeMillis();var room=new Room();UUID owner=room.join("Owner",0,now),viewer=room.join("Viewer",1,now);
        room.open(owner,0,8);room.watch(viewer);room.engine.tick(now);
        var menu=new JsonObject();menu.addProperty("version",4);menu.addProperty("kind","unsupported");menu.addProperty("menu","wigo:unsupported");menu.addProperty("share",true);menu.addProperty("receive",false);menu.addProperty("observers",true);menu.addProperty("y",0);
        for(int i=0;i<60;i++){menu.addProperty("session",i<59?1:2);menu.addProperty("x",i);room.engine.receive(owner,"wigo:activity_v4",WireFrames.encode(menu,room.wire.get(owner),false));}
        room.engine.tick(now+50);
        require(ops(room.log,owner,"observers").stream().anyMatch(j->j.get("session").getAsLong()==2&&j.get("count").getAsInt()==1),"A menu opened during a server pause is not lost");
        require(ops(room.log,owner,"network_reset").isEmpty(),"A normal burst needs no recovery");
        for(int i=0;i<4000;i++){menu.addProperty("x",i%500);room.engine.receive(owner,"wigo:activity_v4",WireFrames.encode(menu,room.wire.get(owner),false));}
        require(ops(room.log,owner,"network_reset").isEmpty(),"A flood is not answered");
        try{Thread.sleep(2700);}catch(InterruptedException stop){throw new AssertionError(stop);}
        menu.addProperty("session",3);room.engine.receive(owner,"wigo:activity_v4",WireFrames.encode(menu,room.wire.get(owner),false));
        require(ops(room.log,owner,"network_reset").size()==1,"The client is asked for a fresh start once after a flood");
        room.wire.get(owner).resetEncoder();room.engine.receive(owner,"wigo:activity_v4",WireFrames.encode(menu,room.wire.get(owner),false));room.engine.tick(now+100);
        require(ops(room.log,owner,"observers").stream().anyMatch(j->j.get("session").getAsLong()==3&&j.get("count").getAsInt()==1),"Menus work again after a flood");
    }
    private static List<JsonObject> ops(Map<UUID,List<JsonObject>> log,UUID id,String op){return log.getOrDefault(id,List.of()).stream().filter(j->j.has("op")&&j.get("op").getAsString().equals(op)).toList();}
    private static void input(RelayEngine engine,UUID id,JsonObject j,WireFrames.Session wire){engine.receive(id,"wigo:gui_v4",WireFrames.encode(j,wire,false));}
    private static void inputActivity(RelayEngine engine,UUID id,boolean share,boolean receive,WireFrames.Session wire,int revision){var j=new JsonObject();j.addProperty("version",4);j.addProperty("kind",share?"gui":"none");j.addProperty("menu",share?"minecraft:inventory":"");j.addProperty("session",1);j.addProperty("window",0);j.addProperty("x",-16);j.addProperty("y",-16);j.addProperty("hover",-1);j.addProperty("share",share);j.addProperty("receive",receive);j.addProperty("rules",revision);engine.receive(id,"wigo:activity_v4",WireFrames.encode(j,wire,false));}
    private static PlayerSnapshot position(UUID id,String name,UUID world,double x,long now){return new PlayerSnapshot(id,name,world,x,64,0,0,false,false,false,now);}
    private static void policy(){String generated=MenuConfig.example();require(MenuConfig.parse(generated).allowClientsWithoutMod(),"Default permits unmodded players");require(!MenuConfig.parse(generated.replace("allow_clients_without_mod = true","allow_clients_without_mod = false")).allowClientsWithoutMod(),"Admin may require WIGO");require(generated.indexOf("allow_clients_without_mod")<generated.indexOf("[menus]"),"Menu-specific options remain last");}
}
