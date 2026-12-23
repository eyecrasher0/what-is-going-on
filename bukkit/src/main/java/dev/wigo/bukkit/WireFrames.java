package dev.wigo.bukkit;
import com.google.gson.*;
import dev.wigo.protocol.*;
import io.netty.buffer.Unpooled;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;

/** Byte-compatible v4/v5 frames, with independent transactional caches per connection. */
public final class WireFrames {
    public static final class Session {
        public boolean negotiated,compact,shortText;
        private CompactCodec.Cache encoder=new CompactCodec.Cache(),decoder=new CompactCodec.Cache();
        private long sent,received;private boolean reset=true;
        public void resetEncoder(){reset=true;}
    }
    public static JsonObject decode(byte[] bytes,int maxChars,Session session){
        if(bytes.length>maxChars*3+64)throw new IllegalArgumentException("Payload length");
        PacketBuffer in=new PacketBuffer(Unpooled.wrappedBuffer(bytes));
        try{
            int marker=in.readVarInt();boolean binary=marker==-5,reset=false;long sequence=0;
            if(binary){if(!session.compact)throw new IllegalArgumentException("Unnegotiated binary frame");reset=in.readBoolean();sequence=in.readVarLong();if(sequence<1||!reset&&sequence!=session.received+1)throw new IllegalArgumentException("Out of sequence");marker=in.readVarInt();}
            int length=in.readVarInt(),limit=maxChars*3;
            if(marker<0||marker>limit||length<0||length>limit||length!=in.readableBytes())throw new IllegalArgumentException("Frame bounds");
            byte[] body=new byte[length];in.readBytes(body);byte[] raw=marker==0?body:inflate(body,marker);
            JsonElement value;
            if(binary){var cache=reset?new CompactCodec.Cache():session.decoder.fork();value=CompactCodec.decode(raw,cache,maxChars);if(!value.isJsonObject()||value.toString().length()>maxChars)throw new IllegalArgumentException("Message shape");session.decoder.assign(cache);session.received=sequence;}
            else{try{String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();if(text.length()>maxChars)throw new IllegalArgumentException("Text length");value=JsonParser.parseString(text);}catch(CharacterCodingException e){throw new IllegalArgumentException("Invalid UTF8",e);}}
            if(!value.isJsonObject())throw new IllegalArgumentException("Message shape");return value.getAsJsonObject();
        }finally{in.release();}
    }
    public static byte[] encode(JsonObject json,Session session,boolean legacy){
        if(json.toString().length()>Wire.MAX_TEXT)throw new IllegalArgumentException("Message budget");
        boolean binary=!legacy&&session.compact,reset=session.reset||session.sent%2048==0;
        var cache=binary?(reset?new CompactCodec.Cache():session.encoder.fork()):null;
        byte[] raw=binary?CompactCodec.encode(json,cache,session.shortText,true,true):json.toString().getBytes(StandardCharsets.UTF_8);
        byte[] packed=deflate(raw);boolean compressed=packed.length+8<raw.length;byte[] data=compressed?packed:raw;
        var out=new PacketBuffer(Unpooled.buffer());
        try{
            if(binary){out.writeVarInt(-5);out.writeBoolean(reset);out.writeVarLong(session.sent+1);}
            out.writeVarInt(compressed?raw.length:0);out.writeVarInt(data.length);out.writeBytes(data);
            if(out.readableBytes()>32766)throw new IllegalArgumentException("Bukkit message budget");
            byte[] result=new byte[out.readableBytes()];out.readBytes(result);
            if(binary){session.encoder.assign(cache);session.sent++;session.reset=false;}return result;
        }finally{out.release();}
    }
    private static byte[] deflate(byte[] raw){Deflater d=new Deflater(6);try{d.setInput(raw);d.finish();byte[] out=new byte[raw.length+64];int size=d.deflate(out);return d.finished()?Arrays.copyOf(out,size):raw;}finally{d.end();}}
    private static byte[] inflate(byte[] bytes,int expected){Inflater d=new Inflater();try{d.setInput(bytes);byte[] raw=new byte[expected+1];int size=0;while(!d.finished()&&size<raw.length){int n=d.inflate(raw,size,raw.length-size);if(n==0)break;size+=n;}if(size!=expected||!d.finished()||d.getRemaining()!=0)throw new IllegalArgumentException("Zlib bounds");return Arrays.copyOf(raw,size);}catch(DataFormatException e){throw new IllegalArgumentException("Invalid zlib",e);}finally{d.end();}}
}
