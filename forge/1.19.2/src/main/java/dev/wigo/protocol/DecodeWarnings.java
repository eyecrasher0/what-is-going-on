package dev.wigo.protocol;

import dev.wigo.Wigo;
import io.netty.handler.codec.DecoderException;

/** Reports unreadable WIGO data at most once a minute, without copying any received text to the log. */
public final class DecodeWarnings {
    private static final long INTERVAL_NANOS=60_000_000_000L;
    private static final DecodeWarnings SHARED=new DecodeWarnings();
    private boolean reported;
    private long last;
    private int skipped;
    DecodeWarnings() {}

    public static void report(RuntimeException failure) {
        String message=SHARED.next(failure,System.nanoTime());
        if(message!=null)Wigo.LOG.warn(message);
    }
    synchronized String next(RuntimeException failure,long now) {
        if(reported&&now-last<INTERVAL_NANOS) {skipped++;return null;}
        String repeated=skipped==0?"":" "+skipped+" more since the last warning.";
        reported=true;last=now;skipped=0;
        return "Could not read WIGO data: "+reason(failure)+". Menus of other players may be missing."
                +" Check that the client and the server use the same WIGO version."+repeated;
    }
    /** Parser messages can quote menu text, so only WIGO's own fixed messages are included. */
    private static String reason(RuntimeException failure) {
        String message=failure.getMessage();
        return failure instanceof DecoderException&&message!=null&&message.contains("WIGO")?message:failure.getClass().getSimpleName();
    }
}
