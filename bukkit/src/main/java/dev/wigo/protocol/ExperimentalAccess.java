package dev.wigo.protocol;
import com.google.gson.*;
import java.util.*;
/** Client-declared mod capabilities; menu access still follows the normal server/owner rules. */
public final class ExperimentalAccess {
    public static final int MAX_MODS=512;
    private ExperimentalAccess(){}
    public static boolean validId(String id){return id!=null&&id.matches("[a-z][a-z0-9_-]{1,63}")&&!dev.wigo.compat.Java8.set("minecraft","wigo","forge","neoforge","fabricloader").contains(id);}
    public static Set<String> read(JsonObject json){
        if(!json.get("enabled").getAsBoolean())return dev.wigo.compat.Java8.set();
        JsonArray values=json.getAsJsonArray("mods");if(values.size()>MAX_MODS||json.toString().length()>8192)throw new IllegalArgumentException("Experimental mod list budget");
        Set<String> result=new HashSet<>();for(JsonElement value:values){String id=value.getAsString();if(!validId(id)||!result.add(id))throw new IllegalArgumentException("Experimental mod identifier");}return dev.wigo.compat.Java8.copySet(result);
    }
    public static boolean allows(String module,Set<String> installed){return module.isEmpty()||validId(module)&&installed.contains(module);}
}
