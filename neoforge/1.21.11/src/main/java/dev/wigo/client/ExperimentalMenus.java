package dev.wigo.client;
import com.google.gson.*;
import dev.wigo.platform.Platform;
import dev.wigo.protocol.*;
import net.minecraft.client.gui.screens.Screen;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
/** Best-effort semantic capture of an explicitly enabled mod screen, using local assets only. */
public final class ExperimentalMenus {
    private static final Map<String,String> owners=new HashMap<>();
    private static final Set<String> installed=new TreeSet<>();
    private static final Map<Class<?>,String> screenOwners=new WeakHashMap<>();
    private static boolean initialized;private static Boolean sent;
    private ExperimentalMenus(){}
    public static boolean capture(Screen screen){
        if(!Settings.shareExperimentalMenus||screen==null||WigoLinks.owns(screen))return false;
        if(VanillaGui.knownScreen(screen)&&!GuiCapture.modContainer(screen))return false;
        return !owner(screen).isEmpty();
    }
    public static String owner(Screen screen){
        if(screen==null)return "";load();return screenOwners.computeIfAbsent(GuiCapture.menuOwnerType(screen),type->{
            try{Object module=Class.class.getMethod("getModule").invoke(type);String id=(String)module.getClass().getMethod("getName").invoke(module);if(id!=null&&installed.contains(id))return id;}catch(ReflectiveOperationException|RuntimeException unnamed){}
            try{return owners.getOrDefault(path(Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI())),"");}catch(Exception missing){return "";}
        });
    }
    public static void reset(){sent=null;}
    public static void tick(){
        if(!WigoClient.connected||!Platform.get().canSendGui())return;
        boolean enabled=Settings.showExperimentalMenus;if(Objects.equals(sent,enabled))return;
        if(!enabled&&sent==null){sent=false;return;}
        load();var j=new JsonObject();j.addProperty("op","experimental_caps");j.addProperty("enabled",enabled);var mods=new JsonArray();int length=80;
        if(enabled)for(String id:installed){if(mods.size()>=ExperimentalAccess.MAX_MODS||length+id.length()+3>8000)break;mods.add(id);length+=id.length()+3;}
        j.add("mods",mods);Platform.get().send(new Wire.Gui(j.toString()));sent=enabled;
    }
    private static String path(Path p){try{return p.toRealPath().toString();}catch(Exception missing){return p.toAbsolutePath().normalize().toString();}}
    private static Object call(Object target,String name)throws ReflectiveOperationException{Method m=target.getClass().getMethod(name);m.setAccessible(true);return m.invoke(target);}
    private static void load(){
        if(initialized)return;initialized=true;
        try{
            Class<?> api=Class.forName("net.fabricmc.loader.api.FabricLoader");Object loader=api.getMethod("getInstance").invoke(null);
            for(Object mod:(Collection<?>)call(loader,"getAllMods")){
                String id=(String)call(call(mod,"getMetadata"),"getId");if(!ExperimentalAccess.validId(id))continue;installed.add(id);
                try{for(Object p:(Collection<?>)call(call(mod,"getOrigin"),"getPaths"))owners.putIfAbsent(path((Path)p),id);}catch(ReflectiveOperationException|RuntimeException nestedOrigin){}
                try{for(Object root:(Collection<?>)call(mod,"getRootPaths")){Path p=(Path)root;var uri=p.toUri();if("jar".equals(uri.getScheme()))p=Paths.get(java.net.URI.create(uri.getRawSchemeSpecificPart().split("!",2)[0]));owners.putIfAbsent(path(p),id);}}catch(ReflectiveOperationException|RuntimeException nestedRoot){}
            }
            return;
        }catch(ReflectiveOperationException|RuntimeException unavailable){}
        for(String api:List.of("net.neoforged.fml.ModList","net.minecraftforge.fml.ModList"))try{
            Object loader=Class.forName(api).getMethod("get").invoke(null);
            for(Object mod:(Collection<?>)call(loader,"getMods")){
                String id=(String)call(mod,"getModId");if(!ExperimentalAccess.validId(id))continue;installed.add(id);
                Object file=call(call(mod,"getOwningFile"),"getFile");owners.putIfAbsent(path((Path)call(file,"getFilePath")),id);
            }
            return;
        }catch(ReflectiveOperationException|RuntimeException unavailable){}
    }
}
