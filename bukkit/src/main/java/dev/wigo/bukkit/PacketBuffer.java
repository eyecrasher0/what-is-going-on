package dev.wigo.bukkit;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

/** The small byte API used by WIGO's existing binary codec, without Minecraft classes. */
public final class PacketBuffer {
    private final ByteBuf buffer;
    public PacketBuffer(ByteBuf buffer){this.buffer=buffer;}
    public int readableBytes(){return buffer.readableBytes();}
    public boolean isReadable(){return buffer.isReadable();}
    public boolean release(){return buffer.release();}
    public PacketBuffer readBytes(byte[] value){buffer.readBytes(value);return this;}
    public PacketBuffer writeBytes(byte[] value){buffer.writeBytes(value);return this;}
    public int readUnsignedByte(){return buffer.readUnsignedByte();}
    public int readUnsignedShort(){return buffer.readUnsignedShort();}
    public boolean readBoolean(){return buffer.readBoolean();}
    public float readFloat(){return buffer.readFloat();}
    public double readDouble(){return buffer.readDouble();}
    public long readLong(){return buffer.readLong();}
    public PacketBuffer writeBoolean(boolean v){buffer.writeBoolean(v);return this;}
    public PacketBuffer writeByte(int v){buffer.writeByte(v);return this;}
    public PacketBuffer writeShort(int v){buffer.writeShort(v);return this;}
    public PacketBuffer writeFloat(float v){buffer.writeFloat(v);return this;}
    public PacketBuffer writeDouble(double v){buffer.writeDouble(v);return this;}
    public PacketBuffer writeLong(long v){buffer.writeLong(v);return this;}
    public int readVarInt(){int value=0;for(int i=0;i<5;i++){int b=readUnsignedByte();value|=(b&127)<<(i*7);if((b&128)==0)return value;}throw new DecoderException("Oversized VarInt");}
    public long readVarLong(){long value=0;for(int i=0;i<10;i++){int b=readUnsignedByte();value|=(long)(b&127)<<(i*7);if((b&128)==0)return value;}throw new DecoderException("Oversized VarLong");}
    public PacketBuffer writeVarInt(int value){do{int b=value&127;value>>>=7;writeByte(value==0?b:b|128);}while(value!=0);return this;}
    public PacketBuffer writeVarLong(long value){do{int b=(int)value&127;value>>>=7;writeByte(value==0?b:b|128);}while(value!=0);return this;}
}
